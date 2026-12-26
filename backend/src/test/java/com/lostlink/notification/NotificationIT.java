package com.lostlink.notification;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.rabbitmq.client.Channel;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class NotificationIT {
    @Autowired JdbcClient db;
    private final UUID member=UUID.randomUUID(), report=UUID.randomUUID();
    private final JavaMailSender mail=mock(JavaMailSender.class);
    private final Channel channel=mock(Channel.class);
    private NotificationWorker worker;

    @BeforeEach void setup() {
        worker=new NotificationWorker(db,null,mock(SimpMessagingTemplate.class),mail,"http://localhost:3000");
        db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Notice tester',?,true)")
                .params(member,member+"@example.test",UUID.randomUUID().toString()).update();
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,colour,
                    attributes,area,location,occurred_at,expires_at)
                values (?,?,'LOST','Pocket notebook','Books','','Description','','','','','Library',
                    ST_MakePoint(77,12)::geography,now(),now()+interval '1 hour')
                """).params(report,member).update();
    }

    @Test void remindersDeduplicateAndCloseOnlyDueActiveReports() {
        worker.expirations();
        worker.expirations();
        assertEquals(1,db.sql("select count(*) from notifications where target=? and kind='EXPIRING'")
                .param(report).query(Integer.class).single());
        db.sql("update item_reports set expires_at=now()-interval '1 minute' where id=?").param(report).update();
        worker.expirations();
        assertEquals("CLOSED",db.sql("select status from item_reports where id=?").param(report).query(String.class).single());
        assertEquals("CANCELLED",db.sql("select state from processing_jobs where report_id=?").param(report).query(String.class).single());
        assertEquals(1,db.sql("select count(*) from notifications where target=? and kind='EXPIRED'")
                .param(report).query(Integer.class).single());
    }

    private long notice() {
        return db.sql("""
                insert into notifications(member,kind,target,dedup,delivery) values (?,'MATCH',?,'fixture','LEASED')
                returning id
                """).params(member,report).query(Long.class).single();
    }

    private void deliver(long id) throws Exception {
        var message=MessageBuilder.withBody(Long.toString(id).getBytes(StandardCharsets.US_ASCII))
                .setType("notification.v1").build();
        message.getMessageProperties().setDeliveryTag(9);
        worker.deliver(message,channel);
    }

    @Test void redeliveryAfterSuccessSkipsDuplicateEmail() throws Exception {
        long id=notice();
        deliver(id);
        deliver(id);
        verify(mail,times(1)).send(any(SimpleMailMessage.class));
        verify(channel,times(2)).basicAck(9,false);
    }

    @Test void failedMailBacksOffAndDeadLettersAtFourthFailure() throws Exception {
        doThrow(new MailSendException("test")).when(mail).send(any(SimpleMailMessage.class));
        long id=notice();
        for (int i=1;i<=4;i++) {
            db.sql("update notifications set delivery='LEASED' where id=?").param(id).update();
            deliver(id);
            assertEquals(i,db.sql("select attempts from notifications where id=?").param(id).query(Integer.class).single());
            assertEquals(i==4?"FAILED":"PENDING",db.sql("select delivery from notifications where id=?")
                    .param(id).query(String.class).single());
        }
        verify(channel,times(3)).basicAck(9,false);
        verify(channel).basicReject(9,false);
    }
}
