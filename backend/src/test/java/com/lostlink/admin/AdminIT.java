package com.lostlink.admin;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class AdminIT {
    @Autowired JdbcClient db;
    @Autowired AdminService service;

    @Test void moderationPreservesHistoryAndDoesNotReturnEvidence() {
        UUID actor=UUID.randomUUID(),owner=UUID.randomUUID(),claimant=UUID.randomUUID();
        UUID report=UUID.randomUUID(),claim=UUID.randomUUID();
        for (var id:List.of(actor,owner,claimant))
            db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Tester','unused',true)")
                    .params(id,id+"@example.test").update();
        service.category(actor,report.toString());
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,colour,
                    attributes,area,location,occurred_at)
                values (?,?,'FOUND','Book',?,'','Red book','','','','','Main','POINT(0 0)',now())
                """).params(report,owner,report.toString()).update();
        db.sql("""
                insert into claims(id,found_id,claimant_id,identifying_details,answer)
                values (?,?,?,'Private details','Private answer')
                """).params(claim,report,claimant).update();
        db.sql("insert into conversation_reports(claim_id,actor,reason) values (?,?,'Spam')")
                .params(claim,claimant).update();
        assertFalse(service.queue(AdminService.Queue.FLAGS,0).toString().contains("Private"));
        service.review(actor,claim,claimant);
        service.close(actor,report,0,"Duplicate");
        assertEquals("REJECTED",db.sql("select status from claims where id=?").param(claim).query(String.class).single());
        assertEquals(3,db.sql("select count(*) from audit_events where actor=?").param(actor).query(Integer.class).single());
        assertThrows(ResponseStatusException.class,()->service.close(actor,report,0,"Repeat"));
    }
}
