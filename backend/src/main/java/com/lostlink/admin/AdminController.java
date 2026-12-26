package com.lostlink.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.NO_CONTENT;

@RestController
@RequestMapping("/api/v1/admin")
class AdminController {
    private final AdminService service;
    AdminController(AdminService service) { this.service=service; }
    private UUID me(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }
    record Decision(@NotNull AdminService.Decision decision) {}
    record Review(@NotNull @PositiveOrZero Long version,@NotBlank @Size(max=160) String reason) {}
    record Category(@NotBlank @Size(max=40) String name) {}

    @GetMapping("/overview")
    Map<String,Object> overview() { return service.overview(); }

    @GetMapping("/queues/{queue}")
    List<Map<String,Object>> queue(@PathVariable AdminService.Queue queue,
                                  @RequestParam(defaultValue="0") @Min(0) @Max(10000) int page) {
        return service.queue(queue,page);
    }

    @PatchMapping("/organizations/{id}") @ResponseStatus(NO_CONTENT)
    void decide(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Decision body) {
        service.decide(me(jwt),id,body.decision());
    }

    @PostMapping("/reports/{id}/close") @ResponseStatus(NO_CONTENT)
    void close(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Review body) {
        service.close(me(jwt),id,body.version(),body.reason());
    }

    @PostMapping("/disputes/{id}") @ResponseStatus(NO_CONTENT)
    void resolve(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestParam boolean reopen,
                 @Valid @RequestBody Review body) {
        service.resolve(me(jwt),id,body.version(),reopen,body.reason());
    }

    @PostMapping("/flags/{id}/{reporter}") @ResponseStatus(NO_CONTENT)
    void review(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID reporter) {
        service.review(me(jwt),id,reporter);
    }

    @PostMapping("/categories") @ResponseStatus(NO_CONTENT)
    void category(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Category body) {
        service.category(me(jwt),body.name());
    }
}
