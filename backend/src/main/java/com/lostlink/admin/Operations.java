package com.lostlink.admin;

import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.CONFLICT;

@Component
public class Operations {
    private final JdbcClient db;
    public Operations(JdbcClient db) { this.db=db; }

    public void record(UUID actor,String event,UUID target,UUID org,String detail) {
        db.sql("insert into audit_events(actor,event,target,org,detail) values (?,?,?,?,?)")
                .params(actor,event,target,org,detail).update();
    }

    public static void changed(int rows) {
        if (rows!=1) throw new ResponseStatusException(CONFLICT);
    }

    public Map<String,Object> metrics(UUID org) {
        String scope=org==null ? "" : " where r.org=:org";
        var sql=db.sql("""
                with reports as (select r.* from item_reports r
                """+scope+"""
                ), totals as (
                    select count(*) filter(where kind='FOUND') as found,
                           count(*) filter(where kind='LOST') as lost,
                           count(*) filter(where status='ACTIVE') as active,
                           count(*) filter(where intake='RECEIVED') as held,
                           count(*) filter(where kind='FOUND' and status='RECOVERED') as recovered,
                           count(*) filter(where kind='LOST' and status='RECOVERED') as linked
                    from reports
                )
                select *,round(100.0*linked/nullif(lost,0),1) as recovery_rate,
                  (select round(avg(extract(epoch from x.confirmed_at-r.created_at))/3600,2)
                   from recoveries x join reports r on r.id=x.lost_id) as average_hours,
                  (select count(*) from claims c join reports r on r.id=c.found_id
                   where c.status in ('SUBMITTED','UNDER_REVIEW','DISPUTED','APPROVED')) as pending_claims,
                  (select count(*) from recoveries x join claims c on c.id=x.claim_id
                   join reports r on r.id=x.found_id where c.suggested and x.lost_id is not null) as confirmed_matches
                from totals
                """);
        return (org==null ? sql : sql.param("org",org)).query().singleRow();
    }
}
