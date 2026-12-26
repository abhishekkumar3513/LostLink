package com.lostlink.claim;

import static org.springframework.http.HttpStatus.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

@Component
class Handover {
    private final JdbcClient db;
    private final ApplicationEventPublisher events;
    private final JavaMailSender mail;
    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec key;

    Handover(JdbcClient db,ApplicationEventPublisher events,JavaMailSender mail,
             @Value("${HANDOVER_SECRET}") String secret) {
        this.db = db;
        this.events = events;
        this.mail = mail;
        byte[] bytes = HexFormat.of().parseHex(secret);
        if (bytes.length < 32) throw new IllegalArgumentException("Missing handover secret");
        key = new SecretKeySpec(bytes,"HmacSHA256");
    }

    byte[] digest(String context,byte[] value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update(context.getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(value);
        } catch (GeneralSecurityException ex) { throw new IllegalStateException(ex); }
    }

    private byte[] codeDigest(UUID id,UUID nonce,String code) {
        return digest("otp:"+id+":"+nonce,code.getBytes(StandardCharsets.US_ASCII));
    }

    void issue(UUID id,UUID claimant) {
        boolean limited = db.sql("""
                select count(*)>=3 or coalesce(max(happened_at)>clock_timestamp()-interval '60 seconds',false)
                from claim_history where claim_id=? and event='CODE_SENT'
                and happened_at>clock_timestamp()-interval '1 hour'
                """).param(id).query(Boolean.class).single();
        if (limited) throw new ResponseStatusException(TOO_MANY_REQUESTS);
        String email = db.sql("select email from users where id=? and verified and not suspended")
                .param(claimant).query(String.class).optional().orElseThrow(() -> new ResponseStatusException(CONFLICT));
        UUID nonce = UUID.randomUUID();
        String code = String.format(Locale.ROOT,"%08d",random.nextInt(100_000_000));
        db.sql("""
                insert into handover_codes(claim_id,digest,nonce,expires_at)
                values (?,?,?,clock_timestamp()+interval '10 minutes')
                on conflict(claim_id) do update set digest=excluded.digest,nonce=excluded.nonce,
                expires_at=excluded.expires_at,issued_at=excluded.issued_at,attempts=0,used_at=null
                """).params(id,codeDigest(id,nonce,code),nonce).update();
        events.publishEvent(new Delivery(email,id,code));
    }

    // Caller holds the report and claim locks. Return failure normally so failed attempts commit.
    boolean consume(UUID id,String code) {
        Boolean valid = db.sql("""
                select digest,nonce from handover_codes where claim_id=? and used_at is null
                and attempts<5 and expires_at>clock_timestamp() for update
                """).param(id).query((r,n) -> MessageDigest.isEqual(r.getBytes(1),
                        codeDigest(id,r.getObject(2,UUID.class),code))).optional().orElse(null);
        if (valid==null) throw new ResponseStatusException(GONE);
        if (!valid) {
            db.sql("update handover_codes set attempts=attempts+1 where claim_id=?").param(id).update();
            return false;
        }
        return db.sql("""
                update handover_codes set used_at=clock_timestamp() where claim_id=? and used_at is null
                and attempts<5 and expires_at>clock_timestamp()
                """).param(id).update()==1;
    }

    private record Delivery(String email,UUID id,String code) {
        @Override public String toString() { return "Handover delivery"; }
    }

    @TransactionalEventListener
    void send(Delivery delivery) {
        var message = new SimpleMailMessage();
        message.setFrom("LostLink <handover@lostlink.test>");
        message.setTo(delivery.email());
        message.setSubject("LostLink handover code");
        message.setText("Claim " + delivery.id() + "\nHandover code: " + delivery.code()
                + "\nExpires in 10 minutes. Share this code only with the finder at collection.");
        try { mail.send(message); }
        catch (MailException failure) {
            LoggerFactory.getLogger(getClass()).warn("Handover email unavailable. Claimant may request a replacement.");
        }
    }
}
