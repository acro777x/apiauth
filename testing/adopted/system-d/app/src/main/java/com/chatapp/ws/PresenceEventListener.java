package com.chatapp.ws;

import com.chatapp.dto.response.PresenceEventResponse;
import com.chatapp.entity.PresenceStatus;
import com.chatapp.security.UserPrincipal;
import com.chatapp.service.PresenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;

/**
 * Tracks online/offline presence off of the WebSocket session lifecycle itself, rather
 * than any explicit REST call: {@link SessionConnectEvent} fires once
 * {@link StompAuthChannelInterceptor} has authenticated the CONNECT frame and attached
 * a {@link UserPrincipal} to the session, {@link SessionDisconnectEvent} fires when
 * that session closes (client disconnect, browser close, network drop, ...). Both are
 * broadcast to {@code /topic/presence} so any connected client can render a live
 * "who's online" list without polling.
 *
 * <p>Simplification for this portfolio project's scope: a user connected from multiple
 * tabs/devices is marked OFFLINE as soon as any one of those sessions disconnects, even
 * if another session is still open. Tracking per-session reference counts would be the
 * next step for a production system.
 */
@Component
public class PresenceEventListener {

    private static final Logger log = LoggerFactory.getLogger(PresenceEventListener.class);

    private final PresenceService presenceService;
    private final SimpMessagingTemplate messagingTemplate;

    public PresenceEventListener(PresenceService presenceService, SimpMessagingTemplate messagingTemplate) {
        this.presenceService = presenceService;
        this.messagingTemplate = messagingTemplate;
    }

    @EventListener
    public void handleSessionConnect(SessionConnectEvent event) {
        UserPrincipal principal = resolve(event.getUser());
        if (principal == null) {
            return;
        }
        try {
            presenceService.markOnline(principal.id());
            log.info("User {} ({}) connected", principal.id(), principal.username());
            messagingTemplate.convertAndSend("/topic/presence",
                    new PresenceEventResponse(principal.id(), principal.username(), PresenceStatus.ONLINE));
        } catch (RuntimeException e) {
            // Presence tracking must never be able to derail WebSocket session
            // lifecycle handling itself -- see the Javadoc on PresenceServiceImpl for
            // why a lost presence update under a rare race is an acceptable trade-off.
            log.warn("Failed to record ONLINE presence for user {}: {}", principal.id(), e.getMessage());
        }
    }

    @EventListener
    public void handleSessionDisconnect(SessionDisconnectEvent event) {
        UserPrincipal principal = resolve(event.getUser());
        if (principal == null) {
            return;
        }
        try {
            presenceService.markOffline(principal.id());
            log.info("User {} ({}) disconnected", principal.id(), principal.username());
            messagingTemplate.convertAndSend("/topic/presence",
                    new PresenceEventResponse(principal.id(), principal.username(), PresenceStatus.OFFLINE));
        } catch (RuntimeException e) {
            log.warn("Failed to record OFFLINE presence for user {}: {}", principal.id(), e.getMessage());
        }
    }

    private UserPrincipal resolve(Principal principal) {
        return principal instanceof UserPrincipal userPrincipal ? userPrincipal : null;
    }
}
