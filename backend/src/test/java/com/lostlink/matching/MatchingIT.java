package com.lostlink.matching;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class MatchingIT {
    @Autowired MatchService service;
    @Autowired JdbcClient db;
    @Autowired ProcessingJobs jobs;
    @Autowired EmbeddingClient client;
    @Autowired com.lostlink.item.ReportQueries reports;

    UUID member() {
        UUID id = UUID.randomUUID();
        db.sql("insert into users(id,email,display_name,password_hash,verified) values (?,?,'Tester','unused',true)")
                .params(id,id+"@example.test").update();
        return id;
    }

    UUID report(UUID owner,String kind,String title,double longitude) {
        UUID id = UUID.randomUUID();
        db.sql("""
                insert into item_reports(id,owner_id,kind,title,category,subcategory,description,brand,model,
                  colour,attributes,area,location,occurred_at)
                values (?,?,?,?,'Bags','',?,'','','','','Library',ST_MakePoint(?,12)::geography,now())
                """).params(id,owner,kind,title,title,longitude).update();
        assertEquals("QUEUED",jobs.current(id).orElseThrow().state());
        var job = sent(id);
        var vectors = client.encode(reports.active(owner,java.util.List.of(id)).get(id));
        service.apply(job,vectors);
        assertEquals("DONE",jobs.current(id).orElseThrow().state());
        return id;
    }

    ProcessingJobs.Job sent(UUID id) {
        db.sql("update processing_jobs set state='SENT' where report_id=?").param(id).update();
        return jobs.current(id).orElseThrow();
    }

    @Test void feedbackRequiresLiveOwnershipAndConflictsAreExcluded() {
        UUID owner=member(),finder=member();
        UUID lost=report(owner,"LOST","Copper travel bag",73);
        UUID found=report(finder,"FOUND","Copper travel bag",73);
        service.feedback(owner,lost,found,0,0,true);
        service.feedback(owner,lost,found,0,0,true);
        assertEquals(1,db.sql("select label from training_pairs where lost_id=?").param(lost).query(Integer.class).single());
        service.feedback(finder,found,lost,0,0,false);
        assertEquals(0,db.sql("select count(*) from training_pairs where lost_id=?").param(lost).query(Integer.class).single());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->service.feedback(finder,lost,found,0,0,false));
        db.sql("update item_reports set version=version+1 where id=?").param(found).update();
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                ()->service.feedback(owner,lost,found,0,0,true));
    }

    @Test
    void repeatedAndStaleDeliveriesCannotReplaceCurrentEmbeddings() {
        UUID owner = member();
        UUID id = report(owner,"LOST","Green hiking bag",77);
        service.refresh(owner,id);
        var job = sent(id);
        var vectors = client.encode(reports.active(owner,java.util.List.of(id)).get(id));
        service.apply(job,vectors);
        // Invalid vectors would fail validation if a duplicate got past the job lock.
        service.apply(job,null);
        assertEquals("DONE",jobs.current(id).orElseThrow().state());
        service.refresh(owner,id);
        var old = sent(id);
        db.sql("update item_reports set version=version+1 where id=?").param(id).update();
        service.apply(old,vectors);
        assertTrue(jobs.input(old.eventId()).isEmpty());
        assertEquals("QUEUED",jobs.current(id).orElseThrow().state());
        assertEquals("PENDING",service.read(owner,id).state());
        for (int i=1;i<=4;i++) {
            var retry = sent(id);
            assertEquals(i,retry.attempt());
            assertEquals(i==4,jobs.fail(retry.eventId(),"INFERENCE"));
            assertFalse(jobs.fail(retry.eventId(),"INFERENCE"));
        }
        assertEquals("FAILED",jobs.current(id).orElseThrow().state());
        service.refresh(owner,id);
        assertEquals(1,jobs.current(id).orElseThrow().attempt());
    }

    private UUID attach(UUID owner,UUID report) {
        UUID org=db.sql("insert into organizations(name,applicant,state) values (?,?,'APPROVED') returning id")
                .params(report.toString(),owner).query(UUID.class).single();
        UUID desk=db.sql("insert into collection_desks(org,name) values (?,'Main') returning id")
                .param(org).query(UUID.class).single();
        db.sql("update item_reports set org=?,desk=?,intake=case when kind='FOUND' then 'REQUESTED' else 'LINKED' end where id=?")
                .params(org,desk,report).update();
        return org;
    }

    @Test
    void existingRecommendationsRespectConsentOnEveryRead() {
        UUID owner=member(),finder=member();
        UUID lost=report(owner,"LOST","Scarlet school bag",72);
        UUID found=report(finder,"FOUND","Scarlet school bag",72);
        UUID a=attach(owner,lost),b=attach(finder,found);
        assertFalse(service.read(owner,lost).matches().stream().anyMatch(p->p.item().id().equals(found)));
        db.sql("update organizations set sharing=true where id in (?,?)").params(a,b).update();
        assertTrue(service.read(owner,lost).matches().stream().anyMatch(p->p.item().id().equals(found)));
        db.sql("update organizations set sharing=false where id=?").param(b).update();
        assertFalse(service.read(finder,found).matches().stream().anyMatch(p->p.item().id().equals(lost)));
    }

    @Test
    void realTextSearchRanksAndInvalidatesBothDirections() {
        UUID owner = member(), other = member();
        String title = "Green canvas hiking backpack";
        UUID lost = report(owner,"LOST",title,77);
        UUID own = report(owner,"FOUND",title,77);
        UUID weak = report(other,"FOUND","Leather handbag with brass zip",77.025);
        UUID strong = report(other,"FOUND",title,77);
        var pairs = service.read(owner,lost).matches();
        assertEquals(strong,pairs.getFirst().item().id());
        assertNull(pairs.getFirst().evidence().components().image());
        assertEquals(1.0,pairs.getFirst().evidence().score(),.0001);
        assertTrue(pairs.stream().noneMatch(p -> p.item().id().equals(own)));
        assertTrue(db.sql("select score < 1 from match_results where lost_id=? and found_id=?")
                .params(lost,weak).query(Boolean.class).single());
        db.sql("update users set suspended=true where id=?").param(other).update();
        assertTrue(service.read(owner,lost).matches().stream().noneMatch(p -> p.item().id().equals(strong)));
        db.sql("update users set suspended=false where id=?").param(other).update();
        db.sql("update item_reports set version=version+1 where id=?").param(lost).update();
        assertEquals("PENDING",service.read(owner,lost).state());
        assertFalse(db.sql("select exists(select 1 from match_results where lost_id=?)").param(lost)
                .query(Boolean.class).single());
        assertTrue(service.read(other,strong).matches().stream().noneMatch(p -> p.item().id().equals(lost)));
    }
}
