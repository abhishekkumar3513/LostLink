package com.lostlink.matching;

import io.swagger.v3.oas.annotations.Hidden;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Hidden
@RestController
class WorkerInputController {
    private final MatchService matches;

    WorkerInputController(MatchService matches) { this.matches = matches; }

    @GetMapping("/internal/jobs/{event}")
    ResponseEntity<EmbeddingClient.Input> input(@PathVariable UUID event) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(matches.input(event));
    }
}
