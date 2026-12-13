package com.lab.apiauth.ws;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Maps user -> live sockets, with the token jti bound at handshake (for close-on-revoke / per-message checks). */
@Component
public class SocketRegistry {
    public record BoundSession(WebSocketSession session, String user, String issuer, String jti) {}

    private final Map<String, BoundSession> bySessionId = new ConcurrentHashMap<>();

    public void register(WebSocketSession session, String user, String issuer, String jti) {
        bySessionId.put(session.getId(), new BoundSession(session, user, issuer, jti));
    }

    public void unregister(WebSocketSession session) {
        bySessionId.remove(session.getId());
    }

    public BoundSession lookup(WebSocketSession session) {
        return bySessionId.get(session.getId());
    }

    /** Snapshot of all bound sessions (periodic revalidation scans this). */
    public List<BoundSession> all() {
        return List.copyOf(bySessionId.values());
    }

    public List<WebSocketSession> sessionsOf(String user) {
        return bySessionId.values().stream()
            .filter(b -> Objects.equals(b.user(), user) && b.session().isOpen())
            .map(BoundSession::session).toList();
    }

    /** Close all sockets for a user (TC-11 mitigation). Returns count closed. Idempotent. */
    public int closeByUser(String user, String reason) {
        int closed = 0;
        for (WebSocketSession s : sessionsOf(user)) {
            try {
                s.close(new CloseStatus(4401, reason));
                closed++;
            } catch (IOException ignored) {
                // already closing/gone; unregister happens in afterConnectionClosed
            }
        }
        return closed;
    }
}
