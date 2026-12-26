package com.lostlink.matching;

import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/items/{id}/matches")
class MatchController {
    private final MatchService matches;

    MatchController(MatchService matches) { this.matches = matches; }

    @GetMapping
    MatchService.Results read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return matches.read(UUID.fromString(jwt.getSubject()),id);
    }

    record Feedback(@NotNull Long version,@NotNull Long candidateVersion,@NotNull Boolean confirmed) {}

    @PostMapping("/{candidate}/feedback")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void feedback(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID candidate,
                  @Valid @RequestBody Feedback body) {
        matches.feedback(UUID.fromString(jwt.getSubject()),id,candidate,body.version(),body.candidateVersion(),body.confirmed());
    }

    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void refresh(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        matches.refresh(UUID.fromString(jwt.getSubject()),id);
    }
}
