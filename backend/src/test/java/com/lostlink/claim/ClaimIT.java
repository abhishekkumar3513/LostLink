package com.lostlink.claim;

import static com.lostlink.claim.Claims.*;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
class ClaimIT {
    @Autowired ClaimService service;
    @Autowired ClaimQueries queries;
    @Autowired JdbcClient db;
    @Autowired Handover handover;
    private final UUID finder=UUID.randomUUID(), owner=UUID.randomUUID(), rival=UUID.randomUUID(), found=UUID.randomUUID();

    private void fixture() {
        for (UUID user:List.of(finder,owner,rival)) {
            db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Claim tester',?,true)")
                    .params(user,user+"@example.test",UUID.randomUUID().toString()).update();
        }
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,colour,
                    attributes,area,location,occurred_at)
                values (?,?,'FOUND','Claim test bag','Bags','','Blue canvas bag','','','','','Library',
                    ST_MakePoint(77,12)::geography,now())
                """).params(found,finder).update();
    }

    private UUID reviewed(UUID actor) throws Exception {
        var submission=new Submission("Blue pocket","Silver zip",null);
        UUID key=UUID.randomUUID();
        UUID claim=service.submit(actor,key,found,submission,null).claimId();
        assertEquals(claim,service.submit(actor,key,found,submission,null).claimId());
        service.act(finder,UUID.randomUUID(),claim,new Command(Action.REVIEW,0L,null));
        return claim;
    }

    private UUID approve() throws Exception {
        fixture();
        UUID claim=reviewed(owner);
        UUID key=UUID.randomUUID();
        var cmd=new Command(Action.APPROVE,1L,null);
        assertEquals(service.act(finder,key,claim,cmd),service.act(finder,key,claim,cmd));
        return claim;
    }

    @Test @Transactional
    void independentDisputeReviewReleasesReservationAndInformsClaimant() throws Exception {
        UUID claim=approve();
        service.act(owner,UUID.randomUUID(),claim,new Command(Action.DISPUTE,2L,null));
        service.moderate(rival,claim,3,true);
        assertEquals("UNDER_REVIEW",queries.detail(owner,claim).claim().status());
        assertEquals("ACTIVE",queries.detail(owner,claim).claim().reportStatus());
        assertTrue(db.sql("select exists(select from notifications where member=? and target=? and dedup like 'resolution:%')")
                .params(owner,claim).query(Boolean.class).single());
        assertThrows(ResponseStatusException.class,()->queries.detail(rival,claim));
    }

    @Test
    void oneWinnerUnderOneHundredConcurrentDecisions() throws Exception {
        fixture();
        try {
            UUID first=reviewed(owner),second=reviewed(rival);
            var start=new CyclicBarrier(100);
            try (var pool=Executors.newVirtualThreadPerTaskExecutor()) {
                List<Future<Integer>> calls=new ArrayList<>();
                for (int i=0;i<100;i++) {
                    UUID candidate=i%2==0?first:second;
                    calls.add(pool.submit(() -> {
                        start.await(30,TimeUnit.SECONDS);
                        try {
                            service.act(finder,UUID.randomUUID(),candidate,new Command(Action.APPROVE,1L,null));
                            return 1;
                        } catch (ResponseStatusException conflict) {
                            assertEquals(409,conflict.getStatusCode().value());
                            return 0;
                        }
                    }));
                }
                int winners=0;
                for (var call:calls) winners+=call.get(90,TimeUnit.SECONDS);
                assertEquals(1,winners);
            }
            assertEquals(1,db.sql("select count(*) from claims where found_id=? and reserved")
                    .param(found).query(Integer.class).single());
            assertEquals(1,db.sql("select count(*) from custody_events where found_id=? and event='RESERVED'")
                    .param(found).query(Integer.class).single());
        } finally {
            // Only the committed fixtures owned by this test are archived.
            for (var c:queries.list(finder,0,false,found)) {
                if (c.reserved()) service.act(finder,UUID.randomUUID(),c.id(),new Command(Action.REJECT,c.version(),null));
            }
            db.sql("update item_reports set status='CLOSED',version=version+1 where id=? and owner_id=?")
                    .params(found,finder).update();
        }
    }

    private void testCode(UUID claim) {
        UUID nonce=UUID.randomUUID();
        db.sql("update handover_codes set nonce=?,digest=? where claim_id=?")
                .params(nonce,handover.digest("otp:"+claim+":"+nonce,"01234567".getBytes(StandardCharsets.US_ASCII)),claim).update();
    }

    @Test @Transactional
    void wrongAttemptsAreCountedOnceAndLockOutValidCode() throws Exception {
        UUID id=approve();
        testCode(id);
        for (int i=0;i<5;i++) {
            UUID key=UUID.randomUUID();
            var wrong=new Command(Action.HANDOVER,2L,"11234567");
            assertEquals("INVALID_CODE",service.act(finder,key,id,wrong).outcome());
            service.act(finder,key,id,wrong);
        }
        assertEquals(5,db.sql("select attempts from handover_codes where claim_id=?").param(id).query(Integer.class).single());
        assertEquals(410,assertThrows(ResponseStatusException.class,() ->
                service.act(finder,UUID.randomUUID(),id,new Command(Action.HANDOVER,2L,"01234567"))).getStatusCode().value());
    }

    @Test @Transactional
    void rejectsChangedPayloadForRepeatedRequestKey() throws Exception {
        fixture();
        UUID key=UUID.randomUUID();
        service.submit(owner,key,found,new Submission("Blue handle","A scratch",null),null);
        assertEquals(409,assertThrows(ResponseStatusException.class,() ->
                service.submit(owner,key,found,new Submission("Blue handle","Different",null),null)).getStatusCode().value());
    }

    @Test @Transactional
    void expiryStopsHandover() throws Exception {
        UUID id=approve();
        testCode(id);
        db.sql("update handover_codes set expires_at=now()-interval '1 minute' where claim_id=?").param(id).update();
        assertEquals(410,assertThrows(ResponseStatusException.class,() ->
                service.act(finder,UUID.randomUUID(),id,new Command(Action.HANDOVER,2L,"01234567"))).getStatusCode().value());
    }

    @Test @Transactional
    void disputeFreezesThenReleasesReservation() throws Exception {
        UUID id=approve();
        service.act(owner,UUID.randomUUID(),id,new Command(Action.DISPUTE,2L,null));
        assertTrue(queries.detail(finder,id).claim().reserved());
        service.act(finder,UUID.randomUUID(),id,new Command(Action.REOPEN,3L,null));
        assertEquals("ACTIVE",queries.detail(owner,id).claim().reportStatus());
        service.act(owner,UUID.randomUUID(),id,new Command(Action.WITHDRAW,4L,null));
        assertEquals("WITHDRAWN",queries.detail(owner,id).claim().status());
    }

    @Test
    void explicitRollbackRestoresCodeAndRecovery(@Autowired org.springframework.transaction.support.TransactionTemplate tx) throws Exception {
        UUID id=approve();
        try {
            testCode(id);
            tx.executeWithoutResult(status -> {
                service.act(finder,UUID.randomUUID(),id,new Command(Action.HANDOVER,2L,"01234567"));
                assertNotNull(queries.detail(owner,id).recoveryId());
                status.setRollbackOnly();
            });
            assertTrue(db.sql("select used_at is null from handover_codes where claim_id=?").param(id).query(Boolean.class).single());
            assertNull(queries.detail(owner,id).recoveryId());
            assertEquals("RESERVED",queries.detail(finder,id).claim().reportStatus());
            assertEquals(0,db.sql("select count(*) from custody_events where found_id=? and event='RETURNED'")
                    .param(found).query(Integer.class).single());
        } finally {
            service.act(finder,UUID.randomUUID(),id,new Command(Action.REJECT,2L,null));
            db.sql("update item_reports set status='CLOSED',version=version+1 where id=?").param(found).update();
        }
    }
}
