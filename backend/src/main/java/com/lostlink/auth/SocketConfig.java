package com.lostlink.auth;

import com.lostlink.chat.ChatService;
import java.security.Principal;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.*;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.config.*;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.messaging.support.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Configuration
@EnableWebSocketMessageBroker
class SocketConfig implements WebSocketMessageBrokerConfigurer {
    private record Identity(UUID member,UUID family,Instant expires) implements Principal {
        public String getName() { return member.toString(); }
    }
    private final Map<String,Identity> sessions=new ConcurrentHashMap<>();
    private final JwtDecoder decoder;
    private final Accounts users;
    private final TokenStore tokens;
    private final ChatService chat;
    private final String[] origins;

    SocketConfig(JwtDecoder decoder,Accounts users,TokenStore tokens,ChatService chat,
                 @Value("${lostlink.origins}") String[] origins) {
        this.decoder=decoder;
        this.users=users;
        this.tokens=tokens;
        this.chat=chat;
        this.origins=origins;
    }

    @Override public void registerStompEndpoints(StompEndpointRegistry endpoints) {
        endpoints.addEndpoint("/ws").setAllowedOrigins(origins);
    }

    @Override public void configureMessageBroker(MessageBrokerRegistry broker) {
        broker.enableSimpleBroker("/queue");
        broker.setApplicationDestinationPrefixes("/app");
        broker.setPreservePublishOrder(true);
    }

    private boolean active(Identity user) {
        return user!=null && user.expires().isAfter(Instant.now()) && tokens.active(user.member(),user.family())
                && users.active(user.member()).isPresent();
    }

    private void authorize(StompHeaderAccessor h) {
        var command=h.getCommand();
        if (command==null || command==StompCommand.DISCONNECT || command==StompCommand.UNSUBSCRIBE) return;
        String session=h.getSessionId();
        if (command==StompCommand.CONNECT || command==StompCommand.STOMP) {
            String auth=h.getFirstNativeHeader("Authorization");
            h.removeNativeHeader("Authorization");
            if (auth!=null && auth.startsWith("Bearer ")) {
                var jwt=decoder.decode(auth.substring(7));
                var identity=new Identity(UUID.fromString(jwt.getSubject()),UUID.fromString(jwt.getClaimAsString("sid")),
                        jwt.getExpiresAt());
                if (active(identity) && sessions.putIfAbsent(session,identity)==null) {
                    h.setUser(identity);
                    return;
                }
            }
        } else {
            Identity identity=sessions.get(session);
            String dest=h.getDestination();
            if (active(identity) && dest!=null && identity.equals(h.getUser())) {
                if (command==StompCommand.SUBSCRIBE && dest.equals("/user/queue/inbox")) return;
                String prefix=switch(command) {
                    case SUBSCRIBE -> "/user/queue/chat/";
                    case SEND -> "/app/chat/";
                    default -> null;
                };
                if (prefix!=null && dest.startsWith(prefix)) {
                    UUID claim=UUID.fromString(dest.substring(prefix.length()));
                    if (dest.equals(prefix+claim) && chat.permitted(identity.member(),claim)) return;
                }
            }
        }
        throw new AccessDeniedException("Private destination");
    }

    @Override public void configureClientInboundChannel(ChannelRegistration channel) {
        channel.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message,MessageChannel ignored) {
                var h=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);
                try { authorize(Objects.requireNonNull(h)); }
                catch (RuntimeException denied) { throw new AccessDeniedException("Private destination"); }
                return message;
            }
        });
    }

    @Override public void configureClientOutboundChannel(ChannelRegistration channel) {
        channel.interceptors(new ChannelInterceptor() {
            @Override public Message<?> preSend(Message<?> message,MessageChannel ignored) {
                var headers=message.getHeaders();
                if (SimpMessageHeaderAccessor.getMessageType(headers)!=SimpMessageType.MESSAGE) return message;
                var identity=sessions.get(SimpMessageHeaderAccessor.getSessionId(headers));
                if (!active(identity)) return null;
                var destination=SimpMessageHeaderAccessor.getDestination(headers);
                if (destination!=null && destination.startsWith("/queue/chat/")) {
                    UUID claim=UUID.fromString(destination.substring("/queue/chat/".length()).split("-user",2)[0]);
                    if (!chat.permitted(identity.member(),claim)) return null;
                }
                return message;
            }
        });
    }

    @EventListener void remove(SessionDisconnectEvent event) { sessions.remove(event.getSessionId()); }
}
