package com.lab.apiauth.ws;

import com.lab.apiauth.security.TicketStore;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

/**
 * Design A: identity from the already-validated Jwt (Authorization header on the
 * Upgrade request; DPoP proof, if C2, already checked by DpopProofFilter on this GET).
 * Design B: identity from a consumed single-use ticket (?ticket=...).
 * Browsers cannot set handshake headers, so never claim Design A is browser behaviour.
 */
@Component
public class AuthHandshakeInterceptor implements HandshakeInterceptor {

    private final TicketStore tickets;

    public AuthHandshakeInterceptor(TicketStore tickets) {
        this.tickets = tickets;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        // Design B: ticket in query (consumed exactly once, 30s TTL).
        String query = request.getURI().getRawQuery();
        if (query != null && query.contains("ticket=")) {
            String ticketId = query.split("ticket=")[1].split("&")[0];
            TicketStore.Ticket t = tickets.consume(ticketId);
            if (t == null) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put("user", t.user());
            attributes.put("issuer", t.issuer());
            attributes.put("jti", t.jti());
            return true;
        }
        // Design A: validated Jwt from Spring Security (header-based upgrade).
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken jat) {
            Jwt jwt = jat.getToken();
            String pu = jwt.getClaimAsString("preferred_username");
            attributes.put("user", pu != null ? pu : jwt.getSubject());
            attributes.put("issuer", jwt.getIssuer().toString());
            attributes.put("jti", jwt.getId());
            return true;
        }
        response.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
        // no-op: identity already bound in attributes
    }
}
