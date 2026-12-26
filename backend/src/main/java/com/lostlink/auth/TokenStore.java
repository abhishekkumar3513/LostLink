package com.lostlink.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

@Repository
class TokenStore {
    enum Purpose { VERIFY, RESET, REFRESH }
    record Ticket(UUID owner, UUID family, Instant expiry) {}

    private final JdbcClient db;
    private final SecureRandom random = new SecureRandom();

    TokenStore(JdbcClient db) { this.db = db; }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    String issue(UUID owner, Purpose purpose, UUID family, Instant expiry) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.sql("insert into session_tokens(digest,user_id,purpose,family,expires_at) values (?,?,?,?,?)")
                .params(digest(raw), owner, purpose.name(), family, expiry.atOffset(ZoneOffset.UTC)).update();
        return raw;
    }

    Optional<Ticket> lookup(String raw, Purpose purpose) {
        if (raw == null || raw.length() != 43) return Optional.empty();
        return db.sql("""
                select user_id, family, expires_at from session_tokens
                where digest=? and purpose=? and expires_at > clock_timestamp()
                """).params(digest(raw), purpose.name())
                .query((rs, row) -> new Ticket(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                        rs.getObject(3, OffsetDateTime.class).toInstant())).optional();
    }

    // Only the transaction that consumes a live token may issue its successor.
    boolean consume(String raw) {
        return db.sql("""
                update session_tokens set used_at=clock_timestamp()
                where digest=? and used_at is null and expires_at > clock_timestamp()
                """).param(digest(raw)).update() == 1;
    }

    boolean active(UUID owner, UUID family) {
        return db.sql("""
                select exists(select from session_tokens where user_id=? and family=? and purpose='REFRESH'
                    and used_at is null and expires_at > clock_timestamp())
                """).params(owner, family).query(Boolean.class).single();
    }

    void revoke(UUID family) {
        db.sql("update session_tokens set used_at=now() where family=? and used_at is null")
                .param(family).update();
    }

    void revoke(UUID owner, Purpose purpose) {
        db.sql("update session_tokens set used_at=now() where user_id=? and purpose=? and used_at is null")
                .params(owner, purpose.name()).update();
    }

    @Scheduled(fixedDelayString = "PT1H")
    void purge() {
        db.sql("delete from session_tokens where expires_at < now()").update();
    }
}
