package com.chatapp.lab;

import com.chatapp.security.JwtService;
import com.chatapp.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * LAB PATCH revocation event for System D (replication system): denylists the
 * caller's access-token jti (upstream /api/auth/logout revokes only the refresh
 * token). Server-side timestamp is the E3 t_rev. STOMP close-on-revoke analogue:
 * interceptor rejects subsequent frames in mitigated modes (no portable
 * session-close API); protected-action survival is the measured outcome.
 */
@RestController
public class LabApiController {

    private final LabDenylist denylist;
    private final JwtService jwtService;
    private final String wsMode;

    public LabApiController(LabDenylist denylist, JwtService jwtService,
                            @Value("${app.ws.mode:baseline}") String wsMode) {
        this.denylist = denylist;
        this.jwtService = jwtService;
        this.wsMode = wsMode;
    }

    @PostMapping("/lab/logout")
    public Map<String, Object> logout(@AuthenticationPrincipal UserPrincipal principal) {
        Instant expiry = Instant.now().plusMillis(jwtService.getAccessTokenExpirationMs());
        denylist.revoke(principal.jti(), expiry);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("revoked_jti", principal.jti() == null ? "" : principal.jti());
        out.put("revocation_timestamp_utc", Instant.now().toString());
        out.put("ws_mode", wsMode);
        return out;
    }
}
