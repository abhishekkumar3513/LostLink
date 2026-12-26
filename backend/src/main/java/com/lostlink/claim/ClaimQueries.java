package com.lostlink.claim;

import static com.lostlink.claim.Claims.*;
import java.sql.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Repository
class ClaimQueries {
    private final JdbcClient db;
    ClaimQueries(JdbcClient db) { this.db=db; }

    private static final String FIELDS = """
            select c.id,c.found_id,r.title,r.owner_id=:actor as reviewer,c.status,c.reserved,c.version,
                   c.created_at,r.status as report_status
            """;
    private static final String SOURCE = """
             from claims c join item_reports r on r.id=c.found_id
            """;
    private static final String SCOPE = " where (r.owner_id=:actor or c.claimant_id=:actor) ";

    private Summary summary(ResultSet r,int n) throws SQLException {
        return new Summary(r.getObject("id",UUID.class),r.getObject("found_id",UUID.class),r.getString("title"),
                r.getBoolean("reviewer"),r.getString("status"),r.getBoolean("reserved"),r.getLong("version"),
                r.getTimestamp("created_at").toInstant(),r.getString("report_status"));
    }

    List<Summary> list(UUID actor,int page,boolean recovered,UUID found) {
        if (page<0 || page>10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String sql=FIELDS+SOURCE+SCOPE+(recovered ? "and c.status='COMPLETED' " : "")
                +(found!=null ? "and c.found_id=:found " : "")
                +"order by c.created_at desc,c.id limit 20 offset :offset";
        var query=db.sql(sql).param("actor",actor).param("offset",page*20);
        if (found!=null) query.param("found",found);
        return query.query(this::summary).list();
    }

    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    Detail detail(UUID actor,UUID id) {
        var row=db.sql(FIELDS+"""
                ,c.identifying_details,c.answer,c.proof_id is not null as proof,
                 case when c.status='APPROVED' then h.expires_at end as expires,x.id as recovery
                """+SOURCE+"""
                left join handover_codes h on h.claim_id=c.id
                left join recoveries x on x.claim_id=c.id
                """+SCOPE+"and c.id=:id").param("actor",actor).param("id",id).query((r,n) -> {
            var expiry=r.getTimestamp("expires");
            return new Detail(summary(r,n),r.getString("identifying_details"),r.getString("answer"),
                    r.getBoolean("proof"),expiry==null ? null : expiry.toInstant(),
                    r.getObject("recovery",UUID.class),List.of(),List.of());
        }).optional().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        var events=db.sql("""
                select h.event,h.happened_at,case when h.actor=r.owner_id then 'Finder' when h.actor=c.claimant_id then 'Claimant' else 'Moderator' end from claim_history h
                join claims c on c.id=h.claim_id join item_reports r on r.id=c.found_id
                where h.claim_id=? order by h.seq
                """).param(id).query(this::event).list();
        var custody=row.claim().reviewer() || row.recoveryId()!=null ? db.sql("""
                select h.event,h.happened_at,case when h.desk is not null then 'Desk' when h.actor=r.owner_id then 'Finder' else 'Moderator' end from custody_events h
                join item_reports r on r.id=h.found_id where h.found_id=? order by h.seq
                """).param(row.claim().foundId()).query(this::event).list() : List.<Event>of();
        return new Detail(row.claim(),row.details(),row.answer(),row.proof(),row.expiresAt(),row.recoveryId(),events,custody);
    }

    private Event event(ResultSet r,int n) throws SQLException {
        return new Event(r.getString(1),r.getTimestamp(2).toInstant(),r.getString(3));
    }
}
