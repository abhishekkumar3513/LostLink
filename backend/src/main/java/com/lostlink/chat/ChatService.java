package com.lostlink.chat;

import static org.springframework.http.HttpStatus.*;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ChatService {
    public record Draft(@NotNull UUID clientId,@NotBlank @Size(max=2000) String body) {}
    record Line(long id,boolean mine,String body,Instant sentAt,Instant readAt) {}
    record Room(UUID id,String title,String peer,boolean finder,String status,boolean blockedByMe,
                boolean blocked,long unread,long lastId) {}
    record Changed(UUID first,UUID second,UUID claim) {}
    private record Pair(UUID other,boolean suspended,String state) {}

    private final JdbcClient db;
    private final ApplicationEventPublisher events;
    ChatService(JdbcClient db,ApplicationEventPublisher events) {
        this.db=db;
        this.events=events;
    }

    private static final String PARTICIPANTS="""
            from claims c join item_reports r on r.id=c.found_id
            join users u on u.id=case when c.claimant_id=:me then r.owner_id else c.claimant_id end
            where (c.claimant_id=:me or r.owner_id=:me)
            """;

    private Pair pair(UUID me,UUID id,boolean lock) {
        var result=db.sql("select u.id,u.suspended,c.status "+PARTICIPANTS+" and c.id=:id"+
                        (lock ? " for update of c" : ""))
                .param("me",me).param("id",id)
                .query((r,n)->new Pair(r.getObject(1,UUID.class),r.getBoolean(2),r.getString(3)))
                .optional().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        if (lock) {
            // Also serialize blocks across separate claims involving the same people.
            String key=me.compareTo(result.other())<0 ? me+":"+result.other() : result.other()+":"+me;
            db.sql("select pg_advisory_xact_lock(hashtextextended(?,7))").param(key).query((r,n)->true).single();
        }
        return result;
    }

    private boolean blocked(UUID me,UUID other) {
        return db.sql("select exists(select from chat_blocks where (actor=? and blocked=?) or (actor=? and blocked=?))")
                .params(me,other,other,me).query(Boolean.class).single();
    }

    public boolean permitted(UUID me,UUID id) {
        var peer=pair(me,id,false);
        return !peer.suspended() && !blocked(me,peer.other());
    }

    List<Room> rooms(UUID me,UUID id,int page) {
        if (page<0 || page>10000) throw new ResponseStatusException(BAD_REQUEST);
        var rows=db.sql("""
                select c.id,r.title,u.display_name,r.owner_id=:me,c.status,
                  exists(select from chat_blocks where actor=:me and blocked=u.id),
                  u.suspended or exists(select from chat_blocks where actor=u.id and blocked=:me),
                  (select count(*) from chat_messages where claim_id=c.id and sender_id<>:me and read_at is null),
                  coalesce((select max(id) from chat_messages where claim_id=c.id),0) as last_id
                """+PARTICIPANTS+(id==null ? "" : " and c.id=:id")+
                " order by last_id desc,c.created_at desc,c.id limit 20 offset :offset")
                .param("me",me).param("offset",20*page);
        if (id!=null) rows.param("id",id);
        return rows.query((r,n)->new Room(r.getObject(1,UUID.class),r.getString(2),r.getString(3),
                r.getBoolean(4),r.getString(5),r.getBoolean(6),r.getBoolean(6)||r.getBoolean(7),
                r.getLong(8),r.getLong(9))).list();
    }

    List<Line> history(UUID me,UUID id,long before) {
        pair(me,id,false);
        return db.sql("""
                select id,sender_id=?,body,sent_at,read_at from chat_messages
                where claim_id=? and id<? order by id desc limit 40
                """).params(me,id,before).query((r,n)->new Line(r.getLong(1),r.getBoolean(2),r.getString(3),
                r.getTimestamp(4).toInstant(),r.getTimestamp(5)==null ? null : r.getTimestamp(5).toInstant())).list();
    }

    @Transactional
    public long send(UUID me,UUID id,Draft draft) {
        Pair p=pair(me,id,true);
        if (p.suspended() || blocked(me,p.other())) throw new ResponseStatusException(FORBIDDEN);
        if (Set.of("COMPLETED","WITHDRAWN","REJECTED").contains(p.state())) throw new ResponseStatusException(CONFLICT);
        String body=draft.body().strip();
        if (body.isBlank() || body.length()>2000 || body.indexOf(0)>=0) throw new ResponseStatusException(BAD_REQUEST);
        var prior=db.sql("select id,claim_id,body from chat_messages where sender_id=? and client_id=?")
                .params(me,draft.clientId()).query((r,n)->{
                    if (!id.equals(r.getObject(2,UUID.class)) || !body.equals(r.getString(3)))
                        throw new ResponseStatusException(CONFLICT);
                    return r.getLong(1);
                }).optional();
        if (prior.isPresent()) return prior.get();
        if (db.sql("select count(*)>=30 from chat_messages where sender_id=? and sent_at>now()-interval '1 minute'")
                .param(me).query(Boolean.class).single()) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        Long line=db.sql("""
                insert into chat_messages(claim_id,sender_id,client_id,body) values (?,?,?,?)
                on conflict(sender_id,client_id) do nothing returning id
                """).params(id,me,draft.clientId(),body).query(Long.class).optional()
                .orElseThrow(()->new ResponseStatusException(CONFLICT));
        db.sql("insert into notifications(member,kind,target,dedup) values (?,'MESSAGE',?,?)")
                .params(p.other(),id,"message:"+line).update();
        events.publishEvent(new Changed(me,p.other(),id));
        return line;
    }

    @Transactional
    void read(UUID me,UUID id,long through) {
        Pair p=pair(me,id,true);
        if (p.suspended() || blocked(me,p.other())) throw new ResponseStatusException(FORBIDDEN);
        int changed=db.sql("""
                update chat_messages set read_at=clock_timestamp() where claim_id=? and sender_id<>?
                and read_at is null and id<=?
                """).params(id,me,through).update();
        if (changed>0) {
            db.sql("""
                    update notifications n set read_at=now() from chat_messages m where n.member=?
                    and n.kind='MESSAGE' and n.target=? and n.read_at is null and n.dedup='message:'||m.id
                    and m.claim_id=n.target and m.id<=?
                    """).params(me,id,through).update();
            events.publishEvent(new Changed(me,p.other(),id));
        }
    }

    @Transactional
    void block(UUID me,UUID id,boolean value) {
        Pair p=pair(me,id,true);
        db.sql(value ? "insert into chat_blocks(actor,blocked) values (?,?) on conflict do nothing" :
                "delete from chat_blocks where actor=? and blocked=?").params(me,p.other()).update();
        events.publishEvent(new Changed(me,p.other(),id));
    }

    void report(UUID me,UUID id,String reason) {
        pair(me,id,false);
        if (reason.strip().length()<3) throw new ResponseStatusException(BAD_REQUEST);
        db.sql("insert into conversation_reports(claim_id,actor,reason) values (?,?,?) on conflict do nothing")
                .params(id,me,reason.strip()).update();
    }
}
