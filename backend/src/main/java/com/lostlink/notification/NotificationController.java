package com.lostlink.notification;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class NotificationController {
    record Notice(long id,String kind,UUID target,Instant at,boolean unread) {}
    record Counts(long alerts,long messages) {}
    record Preferences(@NotNull Boolean matches,@NotNull Boolean claims,@NotNull Boolean messages,@NotNull Boolean reminders) {}
    record Expiry(Instant at) {}
    record Schedule(@NotNull @Min(0) @Max(365) Integer days) {}
    private final JdbcClient db;
    NotificationController(JdbcClient db) { this.db=db; }

    private UUID me(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @GetMapping("/notifications")
    List<Notice> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="9223372036854775807") long before) {
        return db.sql("""
                select id,kind,target,created_at,read_at is null from notifications
                where member=? and id<? order by id desc limit 30
                """).params(me(jwt),before).query((r,n)->new Notice(r.getLong(1),r.getString(2),r.getObject(3,UUID.class),
                r.getTimestamp(4).toInstant(),r.getBoolean(5))).list();
    }

    @GetMapping("/notifications/counts")
    Counts counts(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
                select (select count(*) from notifications where member=:me and read_at is null),
                  (select count(*) from chat_messages m join claims c on c.id=m.claim_id
                   join item_reports r on r.id=c.found_id where m.sender_id<>:me and m.read_at is null
                   and (c.claimant_id=:me or r.owner_id=:me) and not exists
                   (select from chat_blocks where (actor=:me and blocked=m.sender_id) or (actor=m.sender_id and blocked=:me)))
                """).param("me",me(jwt)).query((r,n)->new Counts(r.getLong(1),r.getLong(2))).single();
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal Jwt jwt,@PathVariable long id) {
        if (db.sql("update notifications set read_at=coalesce(read_at,now()) where id=? and member=?")
                .params(id,me(jwt)).update()==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void clear(@AuthenticationPrincipal Jwt jwt) {
        db.sql("update notifications set read_at=now() where member=? and read_at is null").param(me(jwt)).update();
    }

    @GetMapping("/notifications/preferences")
    Preferences preferences(@AuthenticationPrincipal Jwt jwt) {
        return db.sql("""
                select email_alerts,coalesce(p.claims,true),coalesce(p.messages,false),coalesce(p.reminders,true)
                from users u left join notification_preferences p on p.member=u.id where u.id=?
                """).param(me(jwt)).query((r,n)->new Preferences(r.getBoolean(1),r.getBoolean(2),r.getBoolean(3),r.getBoolean(4))).single();
    }

    @Transactional
    @PostMapping("/notifications/preferences")
    Preferences update(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Preferences p) {
        var id=me(jwt);
        db.sql("update users set email_alerts=?,updated_at=now(),version=version+1 where id=?")
                .params(p.matches(),id).update();
        db.sql("""
                insert into notification_preferences(member,claims,messages,reminders) values (?,?,?,?)
                on conflict(member) do update set claims=excluded.claims,messages=excluded.messages,reminders=excluded.reminders
                """).params(id,p.claims(),p.messages(),p.reminders()).update();
        return p;
    }

    @GetMapping("/items/{id}/expiry")
    Expiry expiry(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return db.sql("select expires_at from item_reports where id=? and owner_id=?").params(id,me(jwt))
                .query((r,n)->new Expiry(r.getTimestamp(1)==null?null:r.getTimestamp(1).toInstant()))
                .optional().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PostMapping("/items/{id}/expiry")
    Expiry schedule(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Schedule schedule) {
        if (db.sql("""
                update item_reports set expires_at=now()+nullif(?,0)*interval '1 day'
                where id=? and owner_id=? and status='ACTIVE'
                """).params(schedule.days(),id,me(jwt)).update()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return expiry(jwt,id);
    }
}
