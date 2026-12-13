package com.lab.apiauth.api;

import com.lab.apiauth.security.Denylist;
import com.lab.apiauth.security.TicketStore;
import com.lab.apiauth.ws.SocketRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;

@RestController
public class ApiControllers {

    private final Denylist denylist;
    private final TicketStore tickets;
    private final SocketRegistry sockets;
    private final String wsMode;

    public ApiControllers(Denylist denylist, TicketStore tickets, SocketRegistry sockets,
                          @Value("${app.ws.mode:baseline}") String wsMode) {
        this.denylist = denylist;
        this.tickets = tickets;
        this.sockets = sockets;
        this.wsMode = wsMode;
    }

    private Jwt jwt(Authentication a) {
        if (a instanceof JwtAuthenticationToken jat) return jat.getToken();
        throw new IllegalStateException("no validated Jwt in security context");
    }

    /** OIDC identity: preferred_username when present (Keycloak sub is a UUID), else subject (lab issuer). */
    static String userName(Jwt jwt) {
        String pu = jwt.getClaimAsString("preferred_username");
        return pu != null ? pu : jwt.getSubject();
    }

    /** TC-01 / E1 protected action: return synthetic protected data. Attack success = attacker obtains this. */
    @GetMapping("/api/protected")
    public Map<String, Object> protectedData(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        return Map.of(
            "user", userName(jwt),
            "data", "SYNTHETIC-PROTECTED-DATA",
            "jti", jwt.getId() == null ? "" : jwt.getId());
    }

    /**
     * Revocation event (DECISIONS ③⑧): denylist the caller's jti (never the raw token),
     * timestamp server-side. In close-on-revoke mode also closes that user's sockets (TC-11).
     * In per-message-check mode sockets stay open but messages are rejected per-message.
     * In baseline mode sockets are untouched — E3 measures exactly that gap.
     */
    @PostMapping("/auth/logout")
    public Map<String, Object> logout(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        Instant revokedAt = Instant.now();
        denylist.revoke(jwt.getIssuer().toString(), jwt.getId(), jwt.getExpiresAt(), "logout");
        int closed = 0;
        if ("close-on-revoke".equals(wsMode)) {
            closed = sockets.closeByUser(userName(jwt), "token_revoked");
        }
        return Map.of(
            "revoked_jti", jwt.getId() == null ? "" : jwt.getId(),
            "revocation_timestamp_utc", revokedAt.toString(),
            "ws_mode", wsMode,
            "sockets_closed", closed);
    }

    /** Design B (DECISIONS ①): authenticated HTTP -> 30s single-use ticket for the browser WS handshake. */
    @PostMapping("/auth/ticket")
    public Map<String, Object> ticket(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        TicketStore.Ticket t = tickets.create(jwt.getSubject(), jwt.getIssuer().toString(), jwt.getId());
        return Map.of("ticket", t.id(), "expires_in_seconds", 30, "ws_path", "/ws?ticket=" + t.id());
    }

    @GetMapping("/actuator/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
