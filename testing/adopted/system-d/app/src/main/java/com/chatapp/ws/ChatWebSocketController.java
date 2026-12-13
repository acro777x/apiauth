package com.chatapp.ws;

import com.chatapp.dto.request.SendMessageRequest;
import com.chatapp.dto.response.MessageResponse;
import com.chatapp.security.UserPrincipal;
import com.chatapp.service.MessageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;

/**
 * Handles {@code SEND /app/rooms/{roomId}/send} frames. By the time a frame reaches
 * this handler, {@link StompAuthChannelInterceptor} has already confirmed the sender is
 * authenticated and a member of {@code roomId} -- {@link MessageService#sendMessage}
 * re-checks membership anyway (defense in depth; it has no way of knowing it was only
 * ever reachable through an already-authorized path).
 *
 * <p>The persisted {@link MessageResponse} (with server-generated id/sentAt/
 * senderUsername) is what actually gets broadcast to {@code /topic/rooms/{roomId}} --
 * the persisted row is the source of truth, the broadcast is just a live notification
 * of it.
 */
@Controller
public class ChatWebSocketController {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketController.class);

    private final MessageService messageService;
    private final SimpMessagingTemplate messagingTemplate;

    public ChatWebSocketController(MessageService messageService, SimpMessagingTemplate messagingTemplate) {
        this.messageService = messageService;
        this.messagingTemplate = messagingTemplate;
    }

    @MessageMapping("/rooms/{roomId}/send")
    public void send(@DestinationVariable Long roomId, @Payload SendMessageRequest request, Principal principal) {
        UserPrincipal sender = (UserPrincipal) principal;
        MessageResponse saved = messageService.sendMessage(roomId, sender.id(), request.getContent());
        messagingTemplate.convertAndSend("/topic/rooms/" + roomId, saved);
    }

    /**
     * Anything that escapes the handler above (validation failure, membership race,
     * etc.) is logged and rethrown so the default STOMP infrastructure still turns it
     * into an ERROR frame back to the sender -- explicit, rather than left to chance.
     */
    @MessageExceptionHandler(Exception.class)
    public void handleException(Exception ex) {
        log.warn("Rejected STOMP SEND: {}", ex.getMessage());
        throw new StompAuthenticationException(ex.getMessage());
    }
}
