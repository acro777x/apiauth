package com.lab.apiauth.ws;

import com.lab.apiauth.security.Denylist;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.Map;

/**
 * Raw WS chat handler. Message: {"message_id":"...","to":"<synthetic-user>","body":"synthetic"}
 * Protected-action success = message DELIVERED to the recipient's socket (blueprint §2.4).
 * Mode (DECISIONS ⑨): baseline = no per-message recheck (E3 measures the gap);
 * per-message-check = denylist check per message; close-on-revoke handled at logout.
 * NOTE: raw WS only. If the real app is STOMP, auth/per-message checks belong in a
 * ChannelInterceptor at CONNECT/message time — the HTTP DPoP filter never sees STOMP frames.
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {
    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SocketRegistry registry;
    private final Denylist denylist;
    private final String wsMode;
    private final long periodicSeconds;
    private final java.util.Map<String, Instant> lastPeriodicCheck = new java.util.concurrent.ConcurrentHashMap<>();

    public ChatWebSocketHandler(SocketRegistry registry, Denylist denylist,
                                @Value("${app.ws.mode:baseline}") String wsMode,
                                @Value("${app.ws.periodic-seconds:5}") long periodicSeconds) {
        this.registry = registry;
        this.denylist = denylist;
        this.wsMode = wsMode;
        this.periodicSeconds = periodicSeconds;
    }

    /**
     * Periodic revalidation (DECISIONS ⑫ upgrade): every second, for each open socket
     * whose last check is at least periodic-seconds old, re-check the denylist and
     * close revoked sockets (4401). Zombie window bounded by ~periodic-seconds + scan tick,
     * at a cost of one lookup per session per window (vs per-message lookup).
     */
    @Scheduled(fixedDelay = 1000)
    public void periodicRevocationCheck() {
        if (!"periodic-check".equals(wsMode)) return;
        Instant now = Instant.now();
        for (SocketRegistry.BoundSession bound : registry.all()) {
            if (!bound.session().isOpen()) continue;
            Instant last = lastPeriodicCheck.get(bound.session().getId());
            if (last != null && now.isBefore(last.plusSeconds(periodicSeconds))) continue;
            lastPeriodicCheck.put(bound.session().getId(), now);
            if (denylist.isRevoked(bound.issuer(), bound.jti())) {
                log.info("ws_periodic_close session={} user={} at={}", bound.session().getId(), bound.user(), now);
                try { bound.session().close(new CloseStatus(4401, "token_revoked")); } catch (java.io.IOException ignored) {}
            }
        }
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        String user = String.valueOf(session.getAttributes().getOrDefault("user", ""));
        String issuer = String.valueOf(session.getAttributes().getOrDefault("issuer", ""));
        String jti = session.getAttributes().get("jti") == null ? null : String.valueOf(session.getAttributes().get("jti"));
        registry.register(session, user, issuer, jti);
        log.info("ws_open session={} user={} at={}", session.getId(), user, Instant.now());
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        SocketRegistry.BoundSession bound = registry.lookup(session);
        if (bound == null) return;
        JsonNode node = JSON.readTree(message.getPayload());
        String messageId = node.path("message_id").asText("");
        String to = node.path("to").asText("");

        if ("per-message-check".equals(wsMode) && denylist.isRevoked(bound.issuer(), bound.jti())) {
            log.info("ws_msg_rejected_revoked session={} message_id={} at={}", session.getId(), messageId, Instant.now());
            session.sendMessage(new TextMessage("{\"error\":\"token_revoked\",\"message_id\":\"" + messageId + "\"}"));
            session.close(new CloseStatus(4401, "token_revoked"));
            return;
        }

        int delivered = 0;
        for (WebSocketSession recipient : registry.sessionsOf(to)) {
            if (recipient.isOpen() && !recipient.getId().equals(session.getId())) {
                recipient.sendMessage(new TextMessage(
                    "{\"message_id\":\"" + messageId + "\",\"from\":\"" + bound.user() + "\",\"delivered\":true}"));
                delivered++;
            }
        }
        log.info("ws_msg session={} message_id={} to={} delivered={} mode={} at={}",
            session.getId(), messageId, to, delivered, wsMode, Instant.now());
        session.sendMessage(new TextMessage(
            "{\"ack\":\"" + messageId + "\",\"delivered_count\":" + delivered + "}"));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        registry.unregister(session);
        lastPeriodicCheck.remove(session.getId());
        log.info("ws_close session={} code={} reason={} at={}", session.getId(), status.getCode(), status.getReason(), Instant.now());
    }
}
