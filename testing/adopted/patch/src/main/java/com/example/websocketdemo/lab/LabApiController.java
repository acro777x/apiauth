package com.example.websocketdemo.lab;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Same protected action + revocation event as the internal system (identical semantics). */
@RestController
public class LabApiController {

    private final LabDenylist denylist;
    private final String wsMode;

    public LabApiController(LabDenylist denylist, @Value("${app.ws.mode:baseline}") String wsMode) {
        this.denylist = denylist;
        this.wsMode = wsMode;
    }

    private Jwt jwt(Authentication a) {
        if (a instanceof JwtAuthenticationToken) return ((JwtAuthenticationToken) a).getToken();
        throw new IllegalStateException("no validated Jwt in security context");
    }

    @GetMapping("/api/protected")
    public Map<String, Object> protectedData(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", jwt.getSubject());
        out.put("data", "SYNTHETIC-PROTECTED-DATA");
        out.put("jti", jwt.getId() == null ? "" : jwt.getId());
        return out;
    }

    @PostMapping("/auth/logout")
    public Map<String, Object> logout(Authentication authentication) {
        Jwt jwt = jwt(authentication);
        denylist.revoke(jwt.getIssuer().toString(), jwt.getId(), jwt.getExpiresAt());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("revoked_jti", jwt.getId() == null ? "" : jwt.getId());
        out.put("revocation_timestamp_utc", Instant.now().toString());
        out.put("ws_mode", wsMode);
        out.put("note", "STOMP: no portable session-close API; close-on-revoke enforced at next SEND by StompAuthInterceptor");
        return out;
    }

    @GetMapping("/actuator/health")
    public Map<String, String> health() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("status", "UP");
        return out;
    }
}
