package com.lostlink.claim;

import static com.lostlink.claim.Claims.*;
import com.lostlink.item.PhotoStore;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.*;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
class ClaimController {
    private final ClaimService service;
    private final ClaimQueries queries;
    private final PhotoStore photos;
    ClaimController(ClaimService service,ClaimQueries queries,PhotoStore photos) {
        this.service=service;
        this.queries=queries;
        this.photos=photos;
    }
    private UUID actor(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @PostMapping(value="/items/{found}/claims",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Receipt submit(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID found,
                   @RequestHeader("Idempotency-Key") UUID key,@Valid @RequestPart Submission claim,
                   @RequestPart(required=false) MultipartFile proof) throws IOException {
        return service.submit(actor(jwt),key,found,claim,proof);
    }

    @GetMapping("/claims")
    List<Summary> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page,
                       @RequestParam(defaultValue="false") boolean recovered,@RequestParam(required=false) UUID found) {
        return queries.list(actor(jwt),page,recovered,found);
    }

    @GetMapping("/claims/{id}")
    Detail detail(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return queries.detail(actor(jwt),id);
    }

    @GetMapping(value="/claims/{id}/proof",produces=MediaType.IMAGE_JPEG_VALUE)
    ResponseEntity<byte[]> proof(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(photos.proof(id,actor(jwt)));
    }

    @PostMapping("/claims/{id}/actions")
    ResponseEntity<Receipt> action(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,
                                   @RequestHeader("Idempotency-Key") UUID key,@Valid @RequestBody Command command) {
        Receipt receipt=service.act(actor(jwt),key,id,command);
        return ResponseEntity.status(receipt.outcome().equals("INVALID_CODE") ? 422 : 200).body(receipt);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail rejected(ResponseStatusException failure) {
        return ProblemDetail.forStatusAndDetail(failure.getStatusCode(),"Claim operation could not be completed.");
    }

    @ExceptionHandler({org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ProblemDetail invalid() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,"Check your claim fields.");
    }
}
