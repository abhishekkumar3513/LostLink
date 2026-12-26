package com.lostlink.organization;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1/organizations")
class OrganizationController {
    private final OrganizationService service;
    OrganizationController(OrganizationService service) { this.service=service; }
    private UUID me(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    record Name(@NotBlank @Size(max=90) String name) {}
    record Invite(@Email @NotBlank @Size(max=254) String email) {}
    record Permission(@NotNull OrganizationService.Membership action) {}
    record Policy(@NotNull Boolean enabled) {}
    record Transfer(@NotNull UUID desk,@NotNull @PositiveOrZero Long version) {}
    record Movement(@NotNull OrganizationService.Step step,@NotNull @PositiveOrZero Long version) {}

    @GetMapping
    Map<String,Object> directory(@AuthenticationPrincipal Jwt jwt) { return service.directory(me(jwt)); }

    @PostMapping
    UUID register(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Name body) {
        return service.register(me(jwt),body.name());
    }

    @GetMapping("/{org}")
    Map<String,Object> dashboard(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,
                                @RequestParam(defaultValue="0") @Min(0) @Max(10000) int page) {
        return service.dashboard(me(jwt),org,page);
    }

    @PostMapping("/{org}/members") @ResponseStatus(NO_CONTENT)
    void invite(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@Valid @RequestBody Invite body) {
        service.invite(me(jwt),org,body.email());
    }

    @PatchMapping("/{org}/members/{member}") @ResponseStatus(NO_CONTENT)
    void membership(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@PathVariable UUID member,
                    @Valid @RequestBody Permission body) {
        service.membership(me(jwt),org,member,body.action());
    }

    @PostMapping("/{org}/desks") @ResponseStatus(NO_CONTENT)
    void desk(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@Valid @RequestBody Name body) {
        service.desk(me(jwt),org,body.name());
    }

    @PatchMapping("/{org}/sharing") @ResponseStatus(NO_CONTENT)
    void share(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@Valid @RequestBody Policy body) {
        service.share(me(jwt),org,body.enabled());
    }

    @PostMapping("/{org}/reports/{report}") @ResponseStatus(NO_CONTENT)
    void link(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@PathVariable UUID report,
              @Valid @RequestBody Transfer body) {
        service.link(me(jwt),org,body.desk(),report,body.version());
    }

    @PatchMapping("/{org}/reports/{report}") @ResponseStatus(NO_CONTENT)
    void move(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID org,@PathVariable UUID report,
              @Valid @RequestBody Movement body) {
        service.move(me(jwt),org,report,body.version(),body.step());
    }
}
