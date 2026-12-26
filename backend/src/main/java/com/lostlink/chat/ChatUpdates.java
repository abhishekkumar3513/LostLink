package com.lostlink.chat;

import java.util.List;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
class ChatUpdates {
    private final SimpMessagingTemplate socket;
    ChatUpdates(SimpMessagingTemplate socket) { this.socket=socket; }

    @TransactionalEventListener
    void changed(ChatService.Changed event) {
        for (var id:List.of(event.first(),event.second())) {
            socket.convertAndSendToUser(id.toString(),"/queue/inbox","CHAT");
            socket.convertAndSendToUser(id.toString(),"/queue/chat/"+event.claim(),"CHANGED");
        }
    }
}
