package com.lostlink.organization;

import static com.lostlink.organization.OrganizationService.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@Transactional
class OrganizationIT {
    @Autowired OrganizationService service;
    @Autowired JdbcClient db;

    UUID user() {
        UUID id=UUID.randomUUID();
        db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Desk test','unused',true)")
                .params(id,id+"@example.test").update();
        return id;
    }
    UUID approved(UUID owner) {
        UUID id=service.register(owner,UUID.randomUUID().toString());
        db.sql("update organizations set state='APPROVED' where id=?").param(id).update();
        service.desk(owner,id,"Main");
        return id;
    }
    UUID desk(UUID org) {
        return db.sql("select id from collection_desks where org=?").param(org).query(UUID.class).single();
    }
    boolean allowed(UUID a,UUID b) {
        return db.sql("select matching_allowed(?,?)").params(a,b).query(Boolean.class).single();
    }

    @Test void consentIsBilateralAndRevocable() {
        UUID admin=user(),other=user(),a=approved(admin),b=approved(other);
        assertTrue(allowed(a,a));
        assertFalse(allowed(a,b));
        service.share(admin,a,true);
        assertFalse(allowed(b,a));
        service.share(other,b,true);
        assertTrue(allowed(b,a));
        service.share(admin,a,false);
        assertFalse(allowed(a,b));
        assertThrows(ResponseStatusException.class,()->service.share(admin,b,true));
    }

    @Test void membershipAndCustodyStayScoped() {
        UUID admin=user(),staff=user(),other=user(),a=approved(admin),b=approved(other);
        service.invite(admin,a,staff+"@example.test");
        assertThrows(ResponseStatusException.class,()->service.dashboard(staff,a,0));
        service.membership(staff,a,staff,Membership.ACCEPT);
        assertThrows(ResponseStatusException.class,()->service.desk(staff,a,"Second"));
        assertThrows(ResponseStatusException.class,()->service.dashboard(staff,b,0));
        UUID id=UUID.randomUUID();
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,colour,
                    attributes,area,location,occurred_at)
                values (?,?,'FOUND','Test bag','Bags','','Test bag','','','','','Main','POINT(0 0)',now())
                """).params(id,other).update();
        assertThrows(ResponseStatusException.class,()->service.link(other,a,desk(b),id,0));
        service.link(other,a,desk(a),id,0);
        assertThrows(ResponseStatusException.class,()->service.move(other,b,id,1,Step.RECEIVE));
        service.move(staff,a,id,1,Step.RECEIVE);
        assertThrows(ResponseStatusException.class,()->service.move(other,a,id,2,Step.CANCEL));
        assertThrows(ResponseStatusException.class,()->service.move(staff,a,id,1,Step.RELEASE));
        assertTrue(service.dashboard(staff,a,0).get("reports").toString().contains("RECEIVED"));
        service.move(admin,a,id,2,Step.RELEASE);
        assertEquals(2,db.sql("select count(*) from custody_events where found_id=? and desk is not null")
                .param(id).query(Integer.class).single());
        service.membership(admin,a,staff,Membership.REMOVE);
        assertThrows(ResponseStatusException.class,()->service.dashboard(staff,a,0));
    }
}
