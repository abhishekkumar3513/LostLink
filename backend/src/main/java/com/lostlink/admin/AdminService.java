package com.lostlink.admin;

import static com.lostlink.admin.Operations.changed;
import com.lostlink.item.CategoryCache;
import org.springframework.context.ApplicationEventPublisher;
import com.lostlink.claim.ClaimService;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
class AdminService {
    private final Operations ops;
    private final ClaimService claims;
    private final JdbcClient db;
    private final CategoryCache cache;
    private final ApplicationEventPublisher events;
    AdminService(Operations ops,ClaimService claims,JdbcClient db,CategoryCache cache,ApplicationEventPublisher events) {
        this.cache=cache;
        this.events=events;
        this.ops=ops; this.claims=claims; this.db=db;
    }

    @Transactional(readOnly=true)
    Map<String,Object> overview() {
        var metrics=new LinkedHashMap<>(ops.metrics(null));
        metrics.put("users",db.sql("select count(*) from users").query(Long.class).single());
        metrics.put("failed_tasks",db.sql("select count(*) from processing_jobs where state='FAILED'").query(Long.class).single());
        return Map.of("metrics",metrics,"cache",cache.stats(),
                "categories",db.sql("""
                    select name,count(id) as total from categories left join item_reports on category=name
                    group by name order by total desc,name
                    """).query().listOfRows(),
                "months",db.sql("""
                    select to_char(created_at at time zone 'UTC','YYYY-MM') as name,count(*) as total
                    from item_reports group by 1 order by 1 desc limit 12
                    """).query().listOfRows(),
                "jobs",db.sql("select state as name,count(*) as total from processing_jobs group by state order by state")
                        .query().listOfRows());
    }

    enum Queue {
        ORGANIZATIONS("select id,name,state,applicant from organizations order by (state='PENDING') desc,created_at desc,id"),
        USERS("select id,display_name,email,verified,suspended from users order by created_at desc,id"),
        REPORTS("""
                select id,title,owner_id,kind,version,intake from item_reports where status='ACTIVE'
                order by created_at desc,id
                """),
        DISPUTES("""
                select c.id,c.version,r.title,c.reserved,c.claimant_id,r.owner_id from claims c
                join item_reports r on r.id=c.found_id where c.status='DISPUTED' order by c.created_at,c.id
                """),
        FLAGS("""
                select h.claim_id as id,h.actor,h.reason,
                  case when h.actor=c.claimant_id then r.owner_id else c.claimant_id end as reported
                from conversation_reports h join claims c on c.id=h.claim_id join item_reports r on r.id=c.found_id
                where not h.reviewed order by h.created_at,h.claim_id,h.actor
                """),
        FAILURES("select report_id as id,attempt,failure,updated_at from processing_jobs where state='FAILED' order by updated_at,report_id"),
        AUDIT("select seq as id,actor,event,target,org,detail,happened_at from audit_events order by seq desc");
        final String sql;
        Queue(String sql) { this.sql=sql; }
    }

    List<Map<String,Object>> queue(Queue q,int page) {
        return db.sql(q.sql+" limit 20 offset ?").param(page*20).query().listOfRows();
    }

    enum Decision { APPROVE, REJECT, SUSPEND, RESTORE }
    void decide(UUID actor,UUID org,Decision decision) {
        String before=switch(decision) {
            case APPROVE,REJECT -> "PENDING";
            case SUSPEND -> "APPROVED";
            case RESTORE -> "SUSPENDED";
        };
        String after=switch(decision) {
            case APPROVE,RESTORE -> "APPROVED";
            case SUSPEND -> "SUSPENDED";
            case REJECT -> "REJECTED";
        };
        // Use a fresh snapshot after waiting for an in-flight intake to commit.
        db.sql("select id from organizations where id=? for update").param(org).query(UUID.class).optional();
        changed(db.sql("""
                update organizations set state=? where id=? and state=? and applicant<>?
                and not exists(select from item_reports where org=? and intake='RECEIVED')
                """).params(after,org,before,actor,org).update());
        ops.record(actor,decision.name(),org,org,null);
    }

    void close(UUID actor,UUID id,long version,String reason) {
        changed(db.sql("""
                update item_reports set status='CLOSED',version=version+1,updated_at=now()
                where id=? and version=? and status='ACTIVE' and coalesce(intake,'') not in ('REQUESTED','RECEIVED')
                """).params(id,version).update());
        ops.record(actor,"CLOSE",id,null,reason);
    }

    void resolve(UUID actor,UUID id,long version,boolean reopen,String reason) {
        claims.moderate(actor,id,version,reopen);
        ops.record(actor,reopen?"REOPEN_DISPUTE":"REJECT_DISPUTE",id,null,reason);
    }

    void review(UUID actor,UUID id,UUID reporter) {
        changed(db.sql("update conversation_reports set reviewed=true where claim_id=? and actor=? and not reviewed")
                .params(id,reporter).update());
        ops.record(actor,"REVIEW_FLAG",id,null,reporter.toString());
    }

    void category(UUID actor,String name) {
        changed(db.sql("insert into categories values (?) on conflict do nothing").param(name.strip()).update());
        events.publishEvent(new CategoryCache.CatalogChanged());
        ops.record(actor,"ADD_CATEGORY",actor,null,name.strip());
    }
}
