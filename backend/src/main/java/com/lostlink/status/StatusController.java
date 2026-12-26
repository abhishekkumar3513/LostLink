package com.lostlink.status;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class StatusController {
    private final Connectivity connectivity;

    StatusController(Connectivity connectivity) {
        this.connectivity = connectivity;
    }

    @GetMapping("/api/v1/status")
    public ResponseEntity<Connectivity.Snapshot> status() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(connectivity.check());
    }
}
