package com.lostlink.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1")
public class IdentityController {
    record Registration(@NotBlank @Email @Size(max=254) String email,
                        @NotBlank @Size(min=12,max=72) String password,
                        @NotBlank @Size(min=2,max=60) String displayName) {}
    record Login(@NotBlank @Email @Size(max=254) String email, @NotBlank @Size(max=72) String password) {}
    record Address(@NotBlank @Email @Size(max=254) String email) {}
    record Code(@NotBlank @Size(min=43,max=43) String token) {}
    record Reset(@NotBlank @Size(min=43,max=43) String token,
                 @NotBlank @Size(min=12,max=72) String password) {}
    record Change(@NotBlank @Size(max=72) String currentPassword, @NotBlank @Size(min=12,max=72) String password) {}
    record Edit(@NotBlank @Size(min=2,max=60) String displayName, @NotNull Boolean emailAlerts) {}
    record Suspension(@NotNull Boolean suspended) {}
    record Access(String accessToken) {}
    record Csrf(String token) {}

    private final IdentityService service;
    private final boolean secure;

    IdentityController(IdentityService service, @Value("${lostlink.secure}") boolean secure) {
        this.service = service;
        this.secure = secure;
    }

    @GetMapping("/auth/csrf")
    Csrf csrf(CsrfToken token) { return new Csrf(token.getToken()); }

    @PostMapping("/auth/register")
    @ResponseStatus(ACCEPTED)
    void register(@Valid @RequestBody Registration body) {
        service.register(body.email(), body.password(), body.displayName());
    }

    @PostMapping("/auth/resend")
    @ResponseStatus(ACCEPTED)
    void resend(@Valid @RequestBody Address body) {
        service.requestLink(body.email(), TokenStore.Purpose.VERIFY);
    }

    @PostMapping("/auth/verify")
    @ResponseStatus(NO_CONTENT)
    void verify(@Valid @RequestBody Code body) { service.verify(body.token()); }

    @PostMapping("/auth/password/forgot")
    @ResponseStatus(ACCEPTED)
    void forgot(@Valid @RequestBody Address body) { service.requestLink(body.email(), TokenStore.Purpose.RESET); }

    @PostMapping("/auth/password/reset")
    @ResponseStatus(NO_CONTENT)
    void reset(@Valid @RequestBody Reset body) { service.reset(body.token(), body.password()); }

    private String cookie(String value, Duration age) {
        return ResponseCookie.from("ll_refresh", value).path("/api/v1/auth").httpOnly(true)
                .secure(secure).sameSite("Strict").maxAge(age).build().toString();
    }

    private ResponseEntity<Access> signedIn(IdentityService.Session session) {
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE,
                cookie(session.refresh(), Duration.between(Instant.now(), session.expiry())))
                .body(new Access(session.access()));
    }

    @PostMapping("/auth/login")
    ResponseEntity<Access> login(@Valid @RequestBody Login body) {
        return signedIn(service.login(body.email(), body.password()));
    }

    @PostMapping("/auth/refresh")
    ResponseEntity<Access> refresh(@CookieValue(name="ll_refresh",required=false) String raw) {
        return service.rotate(raw).map(this::signedIn).orElseGet(() ->
                ResponseEntity.status(UNAUTHORIZED).header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build());
    }

    @PostMapping("/auth/logout")
    ResponseEntity<Void> logout(@CookieValue(name="ll_refresh",required=false) String raw) {
        service.logout(raw);
        return clearCookie();
    }

    private ResponseEntity<Void> clearCookie() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO)).build();
    }

    @PostMapping("/auth/password/change")
    ResponseEntity<Void> change(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Change body) {
        service.change(UUID.fromString(jwt.getSubject()), body.currentPassword(), body.password());
        return clearCookie();
    }

    @GetMapping("/users/me")
    Account.Profile me(@AuthenticationPrincipal Jwt jwt) {
        return service.profile(UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/users/me")
    Account.Profile edit(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Edit body) {
        return service.edit(UUID.fromString(jwt.getSubject()), body.displayName(), body.emailAlerts());
    }

    @PatchMapping("/admin/users/{id}/suspension")
    @ResponseStatus(NO_CONTENT)
    void suspend(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Suspension body) {
        service.suspend(UUID.fromString(jwt.getSubject()), id, body.suspended());
    }
}
