package com.lostlink.chat;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class ChatIT {
    @Autowired JdbcClient db;
    @Autowired ChatService chat;
    private final UUID finder=UUID.randomUUID(),claimant=UUID.randomUUID(),outsider=UUID.randomUUID();
    private final UUID found=UUID.randomUUID(),claim=UUID.randomUUID();

    @BeforeEach
    void prepare() {
        for (var id:new UUID[]{finder,claimant,outsider}) {
            db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Chat test',?,true)")
                    .params(id,id+"@example.test",UUID.randomUUID().toString()).update();
        }
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,colour,
                    attributes,area,location,occurred_at)
                values (?,?,'FOUND','Canvas bag','Bags','','Test description','','','','','Library',
                    ST_MakePoint(77,12)::geography,now())
                """).params(found,finder).update();
        db.sql("insert into claims(id,found_id,claimant_id,identifying_details,answer) values (?,?,?,'Test detail','Hidden')")
                .params(claim,found,claimant).update();
    }

    @Test void replayIsIdempotentAndReadCursorDoesNotMarkLaterMessages() {
        var draft=new ChatService.Draft(UUID.randomUUID(),"Is it at the desk?");
        long first=chat.send(claimant,claim,draft);
        assertEquals(first,chat.send(claimant,claim,draft));
        chat.send(claimant,claim,new ChatService.Draft(UUID.randomUUID(),"Thank you"));
        assertEquals(2,chat.rooms(finder,claim,0).getFirst().unread());
        chat.read(finder,claim,first);
        var history=chat.history(claimant,claim,Long.MAX_VALUE);
        assertEquals(2,history.size());
        assertNull(history.getFirst().readAt());
        assertNotNull(history.getLast().readAt());
        assertEquals(1,chat.rooms(finder,claim,0).getFirst().unread());
        assertEquals(1,chat.history(finder,claim,history.getFirst().id()).size());
        assertEquals(2,db.sql("select count(*) from notifications where target=? and kind='MESSAGE'")
                .param(claim).query(Integer.class).single());
    }

    @Test void outsidersCannotReadAndBlockedOrSuspendedPeersCannotSend() {
        assertThrows(ResponseStatusException.class,()->chat.history(outsider,claim,Long.MAX_VALUE));
        assertThrows(ResponseStatusException.class,()->chat.permitted(outsider,claim));
        assertThrows(ResponseStatusException.class,()->chat.report(outsider,claim,"Invalid access"));
        assertTrue(chat.rooms(outsider,null,0).isEmpty());
        chat.block(finder,claim,true);
        assertFalse(chat.permitted(claimant,claim));
        assertFalse(chat.permitted(finder,claim));
        chat.block(finder,claim,false);
        assertTrue(chat.permitted(finder,claim));
        db.sql("update users set suspended=true where id=?").param(finder).update();
        assertThrows(ResponseStatusException.class,()->chat.send(claimant,claim,new ChatService.Draft(UUID.randomUUID(),"Hi")));
    }

    @Test void closedClaimKeepsHistoryReadOnly() {
        chat.send(finder,claim,new ChatService.Draft(UUID.randomUUID(),"Hello"));
        db.sql("update claims set status='WITHDRAWN' where id=?").param(claim).update();
        assertEquals(1,chat.history(claimant,claim,Long.MAX_VALUE).size());
        assertEquals(409,assertThrows(ResponseStatusException.class,()->chat.send(finder,claim,
                new ChatService.Draft(UUID.randomUUID(),"Hi"))).getStatusCode().value());
    }
}
