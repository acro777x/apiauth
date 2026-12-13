package com.example.websocketdemo.lab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * STOMP-phase auth for the ADOPTED system (its HTTP upgrade alone does not bind a
 * STOMP session to a user, so identity is taken at CONNECT — the standard STOMP pattern):
 * - CONNECT: native header "Authorization: Bearer/DPoP <token>" -> validated with the
 *   same JwtDecoder as HTTP; denylisted tokens rejected; user/jti stored in session attributes.
 * - SEND (chat.sendMessage): sender field REWRITTEN to the authenticated user
 *   (upstream trusts client-claimed sender — impersonation hole closed by this layer).
 *   Modes: baseline = no per-message recheck (measures the gap, E3);
 *          per-message-check / close-on-revoke = denylist checked per SEND, revoked -> ERROR + drop.
 *          (STOMP has no portable server-side session-close API in this stack, so the
 *           close-on-revoke analogue is reject-at-next-SEND; measured outcome is
 *           protected-action survival, socket lifetime reported separately.)
 * DPoP proof itself is validated on the HTTP upgrade (DpopUpgradeFilter) in C2.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final JwtDecoder jwtDecoder;
    private final LabDenylist denylist;
    private final String wsMode;

    public StompAuthInterceptor(JwtDecoder labJwtDecoder, LabDenylist denylist,
                                @Value("${app.ws.mode:baseline}") String wsMode) {
        this.jwtDecoder = labJwtDecoder;
        this.denylist = denylist;
        this.wsMode = wsMode;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.wrap(message);
        if (accessor == null || accessor.getMessageType() == null) return message;

        if (SimpMessageType.CONNECT.equals(accessor.getMessageType())) {
            String auth = accessor.getFirstNativeHeader("Authorization");
            if (auth == null) throw new MessagingException("missing Authorization at CONNECT");
            String token = auth.startsWith("Bearer ") ? auth.substring(7).trim()
                    : auth.startsWith("DPoP ") ? auth.substring(5).trim() : null;
            if (token == null) throw new MessagingException("unsupported Authorization scheme at CONNECT");
            Jwt jwt = jwtDecoder.decode(token);
            if (denylist.isRevoked(jwt.getIssuer().toString(), jwt.getId())) {
                throw new MessagingException("token_revoked");
            }
            Map<String, Object> attrs = accessor.getSessionAttributes();
            attrs.put("lab_user", jwt.getSubject());
            attrs.put("lab_jti", jwt.getId());
            attrs.put("lab_issuer", jwt.getIssuer().toString());
            return message;
        }

        if (SimpMessageType.MESSAGE.equals(accessor.getMessageType())
                && accessor.getDestination() != null
                && accessor.getDestination().startsWith("/app/")) {
            Map<String, Object> attrs = accessor.getSessionAttributes();
            Object user = attrs.get("lab_user");
            Object jti = attrs.get("lab_jti");
            Object issuer = attrs.get("lab_issuer");
            if (user == null) throw new MessagingException("unauthenticated SEND");
            if (("per-message-check".equals(wsMode) || "close-on-revoke".equals(wsMode))
                    && denylist.isRevoked(String.valueOf(issuer), jti == null ? null : String.valueOf(jti))) {
                throw new MessagingException("token_revoked");
            }
            // Rewrite client-claimed sender to the authenticated user.
            if (message.getPayload() instanceof byte[]) {
                try {
                    JsonNode node = JSON.readTree((byte[]) message.getPayload());
                    if (node.isObject()) {
                        ((ObjectNode) node).put("sender", String.valueOf(user));
                        byte[] body = JSON.writeValueAsBytes(node);
                        return MessageBuilder.withPayload(body).copyHeaders(message.getHeaders()).build();
                    }
                } catch (Exception ignored) {
                    // non-JSON payload: pass through (upstream ChatMessage is JSON; malformed fails upstream anyway)
                }
            }
        }
        return message;
    }
}
