package com.lostlink.matching;

import com.lostlink.item.Reports.Item;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ProcessingJobs {
    record Job(UUID reportId, long reportVersion, UUID eventId, UUID correlationId,
               int attempt, Instant createdAt, String state, String failure) {}

    private final JdbcClient db;

    ProcessingJobs(JdbcClient db) { this.db = db; }

    private JdbcClient.MappedQuerySpec<Job> map(JdbcClient.StatementSpec query) {
        return query.query((r,n) -> new Job(r.getObject("report_id",UUID.class),r.getLong("report_version"),
                r.getObject("event_id",UUID.class),r.getObject("correlation_id",UUID.class),
                r.getInt("attempt"),r.getTimestamp("created_at").toInstant(),r.getString("state"),r.getString("failure")));
    }

    Optional<Job> current(UUID id) {
        return map(db.sql("select * from processing_jobs where report_id=?").param(id)).optional();
    }

    Optional<Job> input(UUID event) {
        return map(db.sql("select * from processing_jobs where event_id=? and state='SENT'").param(event)).optional();
    }

    // Claim in a single committed statement. An expired lease resends the same event after a crash.
    Optional<Job> claim() {
        return map(db.sql("""
                update processing_jobs set state='SENT',due_at=now()+interval '5 minutes',updated_at=now()
                where report_id=(select j.report_id from processing_jobs j
                  join item_reports r on r.id=j.report_id join users u on u.id=r.owner_id
                  where j.state in ('QUEUED','RETRY','SENT') and j.due_at<=now()
                  and r.status='ACTIVE' and not u.suspended and r.version=j.report_version
                  order by j.due_at limit 1 for update of j skip locked)
                returning *
                """)).optional();
    }

    void release(Job job) {
        db.sql("""
                update processing_jobs set state='RETRY',failure='BROKER',due_at=now()+interval '5 seconds',
                updated_at=now() where event_id=? and state='SENT'
                """).param(job.eventId()).update();
    }

    void enqueue(Item item) {
        db.sql("""
                update processing_jobs set event_id=default,correlation_id=default,state='QUEUED',
                created_at=now(),due_at=now(),updated_at=now(),failure=null,attempt=1
                where report_id=? and report_version=? and state in ('DONE','FAILED')
                """).params(item.id(),item.version()).update();
    }

    void reconcile(RankingPolicy policy) {
        db.sql("""
                update processing_jobs j set state='QUEUED',event_id=default,correlation_id=default,
                    attempt=1,due_at=now(),created_at=now(),updated_at=now(),failure=null
                from report_embeddings e where e.report_id=j.report_id and j.state='DONE'
                and (e.policy<>? or e.text_model<>? or e.image_model<>?)
                """).params(policy.version(),EmbeddingClient.TEXT,EmbeddingClient.IMAGE).update();
    }

    boolean lock(UUID event) {
        return db.sql("select event_id from processing_jobs where event_id=? and state='SENT' for update")
                .param(event).query(UUID.class).optional().isPresent();
    }

    void finish(UUID event) {
        db.sql("update processing_jobs set state='DONE',failure=null,updated_at=now() where event_id=?")
                .param(event).update();
    }

    boolean fail(UUID event, String reason) {
        return db.sql("""
                update processing_jobs set failure=?,updated_at=now(),
                    state=case when attempt=4 then 'FAILED' else 'RETRY' end,
                    due_at=now()+interval '3 seconds' * power(2,attempt-1),
                    event_id=case when attempt=4 then event_id else gen_random_uuid() end,
                    attempt=least(4,attempt+1)
                where event_id=? and state='SENT' returning state='FAILED'
                """).params(reason,event).query(Boolean.class).optional().orElse(false);
    }
}
