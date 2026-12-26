package com.lostlink.organization;

import static com.lostlink.admin.Operations.changed;
import static org.springframework.http.HttpStatus.*;
import com.lostlink.admin.Operations;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class OrganizationService {
    private final JdbcClient db;
    private final Operations ops;
    OrganizationService(JdbcClient db,Operations ops) { this.db=db; this.ops=ops; }

    UUID register(UUID actor,String name) {
        UUID org=db.sql("""
                insert into organizations(name,applicant) values (?,?) on conflict do nothing returning id
                """).params(name.strip(),actor).query(UUID.class).optional()
                .orElseThrow(() -> new ResponseStatusException(CONFLICT));
        db.sql("insert into organization_members values (?,?,'ADMIN',true)").params(org,actor).update();
        ops.record(actor,"REGISTER",org,org,null);
        return org;
    }

    Map<String,Object> directory(UUID actor) {
        return Map.of("mine",db.sql("""
                select o.id,o.name,o.state,m.role,m.accepted from organization_members m
                join organizations o on o.id=m.org where member=? order by o.name
                """).param(actor).query().listOfRows(),
                "desks",db.sql("""
                select d.id,d.org,o.name as organization,d.name from collection_desks d
                join organizations o on o.id=d.org where state='APPROVED' order by o.name,d.name
                """).query().listOfRows());
    }

    // Serialize permission changes and desk actions on the organization before locking a report.
    private void access(UUID actor,UUID org,boolean admin,boolean invitation) {
        db.sql("select id from organizations where id=? and state='APPROVED' for update")
                .param(org).query(UUID.class).optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var role=db.sql("select role from organization_members where org=? and member=? and accepted=?")
                .params(org,actor,!invitation).query(String.class).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        if (admin && !role.equals("ADMIN")) throw new ResponseStatusException(FORBIDDEN);
    }

    Map<String,Object> dashboard(UUID actor,UUID org,int page) {
        access(actor,org,false,false);
        return Map.of("metrics",ops.metrics(org),
                "sharing",db.sql("select sharing from organizations where id=?").param(org).query(Boolean.class).single(),
                "members",db.sql("""
                    select member,display_name,role,accepted from organization_members m join users u on u.id=m.member
                    where org=? order by role,display_name,member
                    """).param(org).query().listOfRows(),
                "reports",db.sql("""
                    select r.id,r.kind,r.status,r.title,r.intake,d.name,r.version from item_reports r
                    join collection_desks d on d.id=r.desk where r.org=?
                    order by (intake in ('REQUESTED','RECEIVED')) desc,r.created_at desc,r.id limit 20 offset ?
                    """).params(org,page*20).query().listOfRows());
    }

    void invite(UUID actor,UUID org,String email) {
        access(actor,org,true,false);
        UUID member=db.sql("""
                insert into organization_members(org,member,role)
                select ?,id,'STAFF' from users where email=lower(?) and verified and not suspended
                on conflict do nothing returning member
                """).params(org,email).query(UUID.class).optional().orElseThrow(() -> new ResponseStatusException(CONFLICT));
        ops.record(actor,"INVITE",member,org,null);
    }

    enum Membership { ACCEPT, DECLINE, REMOVE, PROMOTE, DEMOTE }
    void membership(UUID actor,UUID org,UUID member,Membership action) {
        boolean self=action==Membership.ACCEPT || action==Membership.DECLINE;
        if (self!=actor.equals(member)) throw new ResponseStatusException(FORBIDDEN);
        access(actor,org,!self,self);
        String sql=switch(action) {
            case ACCEPT -> "update organization_members set accepted=true where org=? and member=?";
            case DECLINE,REMOVE -> "delete from organization_members where org=? and member=?";
            case PROMOTE -> "update organization_members set role='ADMIN' where org=? and member=? and accepted and role='STAFF'";
            case DEMOTE -> "update organization_members set role='STAFF' where org=? and member=? and role='ADMIN'";
        };
        changed(db.sql(sql).params(org,member).update());
        ops.record(actor,action.name(),member,org,null);
    }

    void desk(UUID actor,UUID org,String name) {
        access(actor,org,true,false);
        UUID desk=db.sql("insert into collection_desks(org,name) values (?,?) on conflict do nothing returning id")
                .params(org,name.strip()).query(UUID.class).optional().orElseThrow(() -> new ResponseStatusException(CONFLICT));
        ops.record(actor,"ADD_DESK",desk,org,name.strip());
    }

    void share(UUID actor,UUID org,boolean enabled) {
        access(actor,org,true,false);
        changed(db.sql("update organizations set sharing=? where id=?").params(enabled,org).update());
        ops.record(actor,"SHARING",org,org,String.valueOf(enabled));
    }

    void link(UUID actor,UUID org,UUID desk,UUID report,long version) {
        // Any verified owner can submit to a published desk. Membership grants no ownership.
        db.sql("""
                select o.id from organizations o join collection_desks d on d.org=o.id
                where o.id=? and d.id=? and o.state='APPROVED' for update of o
                """).params(org,desk).query(UUID.class).optional().orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        changed(db.sql("""
                update item_reports set org=?,desk=?,intake=case when kind='FOUND' then 'REQUESTED' else 'LINKED' end,
                    version=version+1,updated_at=now()
                where id=? and owner_id=? and version=? and status='ACTIVE' and org is null
                """).params(org,desk,report,actor,version).update());
        ops.record(actor,"SUBMIT",report,org,desk.toString());
    }

    enum Step { RECEIVE, RELEASE, CANCEL, DECLINE }
    void move(UUID actor,UUID org,UUID report,long version,Step step) {
        boolean owner=step==Step.CANCEL;
        if (!owner) access(actor,org,false,false);
        var row=db.sql("""
                select desk,intake,owner_id from item_reports where org=? and id=? and version=? and status='ACTIVE' for update
                """).params(org,report,version).query().listOfRows().stream().findFirst();
        var item=row.orElseThrow(() -> new ResponseStatusException(CONFLICT));
        if (owner && !actor.equals(item.get("owner_id"))) throw new ResponseStatusException(FORBIDDEN);
        String before=(String)item.get("intake");
        boolean release=step==Step.RELEASE;
        boolean detach=owner || step==Step.DECLINE;
        if (!(release ? before.equals("RECEIVED") : before.equals("REQUESTED") || detach && before.equals("LINKED")))
            throw new ResponseStatusException(CONFLICT);
        if (detach) {
            db.sql("update item_reports set org=null,desk=null,intake=null,version=version+1 where id=?")
                    .param(report).update();
        } else {
            db.sql("update item_reports set intake=?,version=version+1 where id=?")
                    .params(release?"RELEASED":"RECEIVED",report).update();
            db.sql("insert into custody_events(found_id,actor,event,desk) values (?,?,?,?)")
                    .params(report,actor,release?"DESK_RELEASED":"DESK_RECEIVED",item.get("desk")).update();
        }
        ops.record(actor,step.name(),report,org,item.get("desk").toString());
    }
}
