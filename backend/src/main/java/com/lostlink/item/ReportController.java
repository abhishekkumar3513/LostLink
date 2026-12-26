package com.lostlink.item;

import static com.lostlink.item.Reports.*;
import static org.springframework.http.MediaType.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ReportController {
    private final ReportQueries queries;
    private final ReportService service;
    private final CategoryCache catalog;
    private final PhotoStore photos;

    ReportController(ReportQueries queries, ReportService service, PhotoStore photos,CategoryCache catalog) {
        this.catalog=catalog;
        this.queries = queries;
        this.service = service;
        this.photos = photos;
    }

    private UUID viewer(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @GetMapping("/categories")
    List<String> categories() { return catalog.list(); }

    @GetMapping("/users/me/reports")
    Counts counts(@AuthenticationPrincipal Jwt jwt) { return queries.counts(viewer(jwt)); }

    @PostMapping("/search/route")
    ResponseEntity<Page> corridor(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Route route) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(queries.corridor(viewer(jwt),route));
    }

    @GetMapping("/search")
    Page search(@AuthenticationPrincipal Jwt jwt, @Valid @ModelAttribute Filter filter) {
        return queries.search(viewer(jwt),filter);
    }

    @GetMapping("/items/{id}")
    Detail detail(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return queries.detail(viewer(jwt),id);
    }

    @PostMapping(value="/items", consumes=MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Detail create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestPart Form report,
                  @RequestPart(required=false) List<MultipartFile> images) {
        return service.save(viewer(jwt),null,report,images == null ? List.of() : images);
    }

    @PatchMapping(value="/items/{id}", consumes=MULTIPART_FORM_DATA_VALUE)
    Detail edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestPart Form report,
                @RequestPart(required=false) List<MultipartFile> images) {
        return service.save(viewer(jwt),id,report,images == null ? List.of() : images);
    }

    @PostMapping("/items/{id}/status")
    Detail end(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Transition body) {
        return service.end(viewer(jwt),id,body);
    }

    @GetMapping(value="/media/{id}",produces=IMAGE_JPEG_VALUE)
    ResponseEntity<byte[]> image(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(photos.read(id,viewer(jwt)));
    }

    @GetMapping("/users/me/photo")
    List<UUID> avatar(@AuthenticationPrincipal Jwt jwt) { return photos.avatar(viewer(jwt)); }

    @PostMapping(value="/users/me/photo",consumes=MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void avatar(@AuthenticationPrincipal Jwt jwt, @RequestPart MultipartFile image) {
        photos.avatar(viewer(jwt),image);
    }
}
