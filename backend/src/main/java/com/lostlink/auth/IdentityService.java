package com.lostlink.auth;

import static com.lostlink.auth.TokenStore.Purpose.*;
import static org.springframework.http.HttpStatus.*;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
class IdentityService {
    record Session(String access, String refresh, Instant expiry) {}
    private final Accounts accounts;
    private final JdbcClient db;
    private final TokenStore tokens;
    private final BCryptPasswordEncoder passwords;
    private final JwtEncoder encoder;
    private final ApplicationEventPublisher events;
    private final String dummyHash;

    IdentityService(Accounts accounts, JdbcClient db, TokenStore tokens, BCryptPasswordEncoder passwords,
                    JwtEncoder encoder, ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.db = db;
        this.tokens = tokens;
        this.passwords = passwords;
        this.encoder = encoder;
        this.events = events;
        dummyHash = passwords.encode(UUID.randomUUID().toString());
    }

    private String email(String email) { return email.strip().toLowerCase(Locale.ROOT); }

    private String name(String name) {
        String trimmed = name.strip();
        if (trimmed.length() < 2 || trimmed.codePoints().anyMatch(Character::isISOControl))
            throw new ResponseStatusException(BAD_REQUEST);
        return trimmed;
    }

    private void validatePassword(String password) {
        if (password.isBlank() || password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(BAD_REQUEST);
    }

    private Account lock(UUID id) {
        return accounts.lock(id).orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED));
    }

    void register(String address, String password, String displayName) {
        validatePassword(password);
        String normalized = email(address);
        UUID id = UUID.randomUUID();
        int created = db.sql("""
                insert into users(id,email,password_hash,display_name) values (?,?,?,?)
                on conflict (email) do nothing
                """).params(id, normalized, passwords.encode(password), name(displayName)).update();
        if (created == 1) {
            db.sql("insert into user_roles(user_id,role) values (?,'USER')").param(id).update();
            send(id, normalized, VERIFY);
        }
    }

    void requestLink(String address, TokenStore.Purpose purpose) {
        accounts.findByEmail(email(address)).ifPresent(found -> {
            Account owner = lock(found.id);
            if (!owner.suspended && owner.verified == (purpose == RESET))
                send(owner.id, owner.email, purpose);
        });
    }

    private void send(UUID id, String address, TokenStore.Purpose purpose) {
        tokens.revoke(id, purpose);
        var lifetime = purpose == VERIFY ? Duration.ofDays(1) : Duration.ofMinutes(20);
        String token = tokens.issue(id, purpose, UUID.randomUUID(), Instant.now().plus(lifetime));
        events.publishEvent(new AccountMail.Link(address, purpose == VERIFY, token));
    }

    private Account redeem(String raw, TokenStore.Purpose purpose) {
        var ticket = tokens.lookup(raw, purpose).orElseThrow(() -> new ResponseStatusException(BAD_REQUEST));
        Account account = lock(ticket.owner());
        if (account.suspended || !tokens.consume(raw)) throw new ResponseStatusException(BAD_REQUEST);
        return account;
    }

    void verify(String raw) { redeem(raw, VERIFY).verified = true; }

    void reset(String raw, String password) {
        validatePassword(password);
        replacePassword(redeem(raw, RESET), password);
    }

    void change(UUID id, String current, String password) {
        validatePassword(current);
        validatePassword(password);
        Account account = lock(id);
        if (!passwords.matches(current, account.passwordHash)) throw new ResponseStatusException(FORBIDDEN);
        replacePassword(account, password);
    }

    private void replacePassword(Account account, String password) {
        account.passwordHash = passwords.encode(password);
        tokens.revoke(account.id, RESET);
        tokens.revoke(account.id, REFRESH);
    }

    Session login(String address, String password) {
        validatePassword(password);
        var id = db.sql("select id from users where email=?").param(email(address)).query(UUID.class).optional();
        Account owner = id.map(this::lock).orElse(null);
        if (!passwords.matches(password, owner == null ? dummyHash : owner.passwordHash)
                || owner == null || owner.suspended || !owner.verified)
            throw new ResponseStatusException(UNAUTHORIZED);
        return issue(owner.id, UUID.randomUUID(), Instant.now().plus(Duration.ofDays(7)));
    }

    private Session issue(UUID id, UUID family, Instant expiry) {
        String refresh = tokens.issue(id, REFRESH, family, expiry);
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer("lostlink").subject(id.toString())
                .id(UUID.randomUUID().toString()).claim("sid", family.toString())
                .issuedAt(now).expiresAt(now.plusSeconds(600)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String access = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Session(access, refresh, expiry);
    }

    Optional<Session> rotate(String raw) {
        return tokens.lookup(raw, REFRESH).flatMap(ticket -> {
            Account owner = lock(ticket.owner());
            if (!tokens.consume(raw) || owner.suspended || !owner.verified) {
                // Commit revocation even though the HTTP layer will return 401.
                tokens.revoke(ticket.family());
                return Optional.empty();
            }
            return Optional.of(issue(owner.id, ticket.family(), ticket.expiry()));
        });
    }

    void logout(String raw) {
        tokens.lookup(raw, REFRESH).ifPresent(ticket -> {
            lock(ticket.owner());
            tokens.revoke(ticket.family());
        });
    }

    Account.Profile profile(UUID id) {
        return accounts.active(id).orElseThrow(() -> new ResponseStatusException(UNAUTHORIZED)).profile();
    }

    Account.Profile edit(UUID id, String displayName, boolean alerts) {
        var account = lock(id);
        account.displayName = name(displayName);
        account.emailAlerts = alerts;
        return account.profile();
    }

    void suspend(UUID actor, UUID id, boolean suspended) {
        if (actor.equals(id)) throw new ResponseStatusException(CONFLICT);
        Account account = accounts.lock(id).orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        account.suspended = suspended;
        db.sql("insert into audit_events(actor,event,target) values (?,?,?)")
                .params(actor,suspended?"SUSPEND_USER":"RESTORE_USER",id).update();
        if (suspended) {
            tokens.revoke(id, REFRESH);
            tokens.revoke(id, RESET);
            tokens.revoke(id, VERIFY);
        }
    }
}
