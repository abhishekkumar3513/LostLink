package com.lostlink.chat;

import static com.lostlink.chat.ChatService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/conversations")
class ChatController {
    record Read(@Positive long through) {}
    record Block(@NotNull Boolean blocked) {}
    record Report(@NotBlank @Size(min=3,max=500) String reason) {}
    private final ChatService chat;
    ChatController(ChatService chat) { this.chat=chat; }
    private UUID me(Jwt jwt) { return UUID.fromString(jwt.getSubject()); }

    @GetMapping
    List<Room> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page) {
        return chat.rooms(me(jwt),null,page);
    }

    @GetMapping("/{id}")
    Room room(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id) {
        return chat.rooms(me(jwt),id,0).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/{id}/messages")
    List<Line> history(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,
                       @RequestParam(defaultValue="9223372036854775807") long before) {
        return chat.history(me(jwt),id,before);
    }

    @PostMapping("/{id}/messages")
    long send(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Draft draft) {
        return chat.send(me(jwt),id,draft);
    }

    @MessageMapping("/chat/{id}")
    void sendSocket(java.security.Principal principal,@DestinationVariable UUID id,@Valid @Payload Draft draft) {
        chat.send(UUID.fromString(principal.getName()),id,draft);
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/read")
    void read(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Read read) {
        chat.read(me(jwt),id,read.through());
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/block")
    void block(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Block block) {
        chat.block(me(jwt),id,block.blocked());
    }

    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PostMapping("/{id}/report")
    void report(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Report report) {
        chat.report(me(jwt),id,report.reason());
    }
}
