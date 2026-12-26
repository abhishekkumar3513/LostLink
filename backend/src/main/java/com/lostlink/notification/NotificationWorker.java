package com.lostlink.notification;

import com.rabbitmq.client.Channel;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name="lostlink.jobs",havingValue="true")
class NotificationWorker {
    private static final String EXCHANGE="lostlink.notifications";
    private static final String QUEUE="notification.queue";
    private final JdbcClient db;
    private final RabbitTemplate rabbit;
    private final SimpMessagingTemplate socket;
    private final JavaMailSender sender;
    private final String origin;

    NotificationWorker(JdbcClient db,RabbitTemplate rabbit,SimpMessagingTemplate socket,JavaMailSender sender,
                       @Value("${lostlink.origin}") String origin) {
        this.db=db;
        this.rabbit=rabbit;
        this.socket=socket;
        this.sender=sender;
        this.origin=origin;
    }

    @Bean static Declarables notificationTopology() {
        var exchange=new DirectExchange(EXCHANGE,true,false);
        var work=QueueBuilder.durable(QUEUE).deadLetterExchange(EXCHANGE).deadLetterRoutingKey("dead").build();
        var dead=QueueBuilder.durable("notification.dead.queue").build();
        return new Declarables(exchange,work,dead,BindingBuilder.bind(work).to(exchange).with("deliver"),
                BindingBuilder.bind(dead).to(exchange).with("dead"));
    }

    @Scheduled(fixedDelayString="PT30S")
    @Transactional
    void expirations() {
        db.sql("""
                insert into notifications(member,kind,target,dedup)
                select owner_id,'EXPIRING',id,'expiry:'||id||':'||extract(epoch from expires_at)
                from item_reports where status='ACTIVE' and coalesce(intake,'') not in ('REQUESTED','RECEIVED') and expires_at>now() and expires_at<=now()+interval '1 day'
                on conflict do nothing
                """).update();
        db.sql("""
                with expired as (
                    update item_reports set status='CLOSED',updated_at=now(),version=version+1
                    where status='ACTIVE' and coalesce(intake,'') not in ('REQUESTED','RECEIVED') and expires_at<=now() returning owner_id,id
                ) insert into notifications(member,kind,target,dedup)
                select owner_id,'EXPIRED',id,'closed:'||id from expired
                """).update();
    }

    @Scheduled(fixedDelayString="PT2S")
    void publish() {
        for (int i=0;i<16;i++) {
            var row=db.sql("""
                    update notifications set delivery='LEASED',due_at=now()+interval '2 minutes'
                    where id=(select id from notifications where delivery in ('PENDING','LEASED')
                    and due_at<=now() order by due_at,id limit 1 for update skip locked)
                    returning id
                    """).query(Long.class).optional();
            if (row.isEmpty()) return;
            Long id=row.get();
            try {
                var confirmation=new CorrelationData();
                var message=MessageBuilder.withBody(Long.toString(id).getBytes(java.nio.charset.StandardCharsets.US_ASCII))
                        .setMessageId("notice:"+id).setCorrelationId("notice:"+id).setType("notification.v1")
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
                rabbit.send(EXCHANGE,"deliver",message,confirmation);
                if (!confirmation.getFuture().get(5,TimeUnit.SECONDS).isAck() || confirmation.getReturned()!=null)
                    throw new IOException("Notification publication unconfirmed");
            } catch (Exception failure) {
                if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                db.sql("""
                        update notifications set delivery='PENDING',due_at=now()+interval '10 seconds'
                        where id=? and delivery='LEASED'
                        """).param(id).update();
                return;
            }
        }
    }

    private record Target(UUID member,String email,String kind,boolean enabled) {}

    private Target target(long id) {
        return db.sql("""
                select n.member,u.email,n.kind,
                  case n.kind when 'MATCH' then u.email_alerts and exists(
                    select from item_reports r where r.id=n.target and r.status='ACTIVE')
                  when 'MESSAGE' then coalesce(p.messages,false) and n.read_at is null and not exists(
                    select from chat_blocks b join claims c on c.id=n.target join item_reports r on r.id=c.found_id
                    where (b.actor=c.claimant_id and b.blocked=r.owner_id) or (b.actor=r.owner_id and b.blocked=c.claimant_id))
                  when 'CODE_SENT' then false
                  when 'EXPIRING' then coalesce(p.reminders,true)
                  when 'EXPIRED' then coalesce(p.reminders,true)
                  else coalesce(p.claims,true) end
                from notifications n join users u on u.id=n.member
                left join notification_preferences p on p.member=u.id
                where n.id=? and n.delivery='LEASED' and u.verified and not u.suspended
                """).param(id).query((r,n)->new Target(r.getObject(1,UUID.class),r.getString(2),r.getString(3),
                r.getBoolean(4))).optional().orElse(null);
    }

    private void email(Target recipient) {
        var message=new SimpleMailMessage();
        message.setFrom("LostLink <alerts@lostlink.test>");
        message.setTo(recipient.email());
        String subject=switch(recipient.kind()) {
            case "MATCH" -> "Potential match detected";
            case "MESSAGE" -> "New private message";
            case "EXPIRING" -> "Your report expires within a day";
            case "EXPIRED" -> "Your report has expired";
            case "COMPLETED" -> "Recovery completed";
            default -> "Claim update";
        };
        message.setSubject("LostLink · "+subject);
        message.setText(subject+".\n\nSign in to view your notifications.\n"+origin+"/notifications");
        sender.send(message);
    }

    // A single listener handles leases sequentially. A redelivery after a terminal update is a no-op.
    @RabbitListener(queues=QUEUE,concurrency="1")
    void deliver(Message message,Channel channel) throws IOException {
        long tag=message.getMessageProperties().getDeliveryTag();
        long id;
        try {
            if (!"notification.v1".equals(message.getMessageProperties().getType())) throw new NumberFormatException();
            id=Long.parseLong(new String(message.getBody(),java.nio.charset.StandardCharsets.US_ASCII));
        } catch (NumberFormatException invalid) { channel.basicReject(tag,false); return; }
        boolean dead=false;
        try {
            Target target=target(id);
            if (target!=null) {
                socket.convertAndSendToUser(target.member().toString(),"/queue/inbox","NOTICE");
                if (target.enabled()) email(target);
            }
            db.sql("update notifications set delivery=? where id=? and delivery='LEASED'")
                    .params(target!=null && target.enabled()?"SENT":"SKIPPED",id).update();
        } catch (MailException failure) {
            dead=db.sql("""
                    update notifications set attempts=attempts+1,
                      delivery=case when attempts>=3 then 'FAILED' else 'PENDING' end,
                      due_at=now()+interval '10 seconds'*power(2,attempts)
                    where id=? and delivery='LEASED' returning delivery='FAILED'
                    """).param(id).query(Boolean.class).optional().orElse(false);
        } catch (RuntimeException unavailable) {
            // Lease expiration retries the durable database row even if the broker copy is rejected.
            dead=true;
        }
        if (dead) channel.basicReject(tag,false);
        else channel.basicAck(tag,false);
    }
}
