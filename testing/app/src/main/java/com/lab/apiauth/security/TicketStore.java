package com.lab.apiauth.security;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Design-B single-use WS ticket (DECISIONS ①): issued by authenticated
 * POST /auth/ticket, TTL 30 s, consumed exactly once at the WS handshake.
 * Bound to user + token jti so revocation/close-on-revoke can target it.
 */
@Component
public class TicketStore {
    public record Ticket(String id, String user, String issuer, String jti, Instant expiresAt) {}

    private final Map<String, Ticket> tickets = new ConcurrentHashMap<>();

    public Ticket create(String user, String issuer, String jti) {
        Ticket t = new Ticket(UUID.randomUUID().toString(), user, issuer, jti, Instant.now().plusSeconds(30));
        tickets.put(t.id(), t);
        return t;
    }

    /** @return ticket if present and unexpired (and removes it); otherwise null. */
    public Ticket consume(String id) {
        if (id == null) return null;
        Ticket t = tickets.remove(id);
        if (t == null || Instant.now().isAfter(t.expiresAt())) return null;
        return t;
    }
}
