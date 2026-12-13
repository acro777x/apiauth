package com.example.java_chatroom.lab;

import com.example.java_chatroom.component.OnlineUserManager;
import com.example.java_chatroom.model.User;
import com.example.java_chatroom.model.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Same protected action + revocation event as Systems A/B, validated manually
 * (upstream auth is HttpSession; JWT/DPoP experiment paths are additive).
 * /auth/logout revokes the access-token jti on the denylist; in close-on-revoke
 * mode it also closes the user's live socket via upstream OnlineUserManager.
 */
@RestController
public class LabApiController {

    @Resource private UserMapper userMapper;
    @Resource private OnlineUserManager onlineUserManager;

    private final JwtDecoder jwtDecoder;
    private final LabDenylist denylist;
    private final LabDpopValidator dpopValidator;
    private final boolean dpopEnabled;
    private final String wsMode;

    public LabApiController(JwtDecoder labJwtDecoder, LabDenylist denylist, LabDpopValidator dpopValidator,
                            @Value("${app.dpop.enabled:false}") boolean dpopEnabled,
                            @Value("${app.ws.mode:baseline}") String wsMode) {
        this.jwtDecoder = labJwtDecoder;
        this.denylist = denylist;
        this.dpopValidator = dpopValidator;
        this.dpopEnabled = dpopEnabled;
        this.wsMode = wsMode;
    }

    private Jwt authenticate(HttpServletRequest req) {
        String auth = req.getHeader("Authorization");
        boolean isDpop = auth != null && auth.startsWith("DPoP ");
        String token = isDpop ? auth.substring(5).trim()
                : auth != null && auth.startsWith("Bearer ") ? auth.substring(7).trim() : null;
        if (token == null) throw new IllegalArgumentException("missing_token");
        Jwt jwt = jwtDecoder.decode(token);
        if (denylist.isRevoked(jwt.getIssuer().toString(), jwt.getId()))
            throw new IllegalArgumentException("token_revoked");
        if (dpopEnabled) {
            if (!isDpop) throw new IllegalArgumentException("missing_dpop_scheme");
            String htu = LabDpopValidator.normaliseHtu(req.getScheme() + "://" + req.getHeader("Host") + req.getRequestURI());
            dpopValidator.validate(jwt, token, req.getHeader("DPoP"), req.getMethod(), htu);
        }
        return jwt;
    }

    @GetMapping("/api/protected")
    public ResponseEntity<Map<String, Object>> protectedData(HttpServletRequest req) {
        try {
            Jwt jwt = authenticate(req);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("user", jwt.getSubject());
            out.put("data", "SYNTHETIC-PROTECTED-DATA");
            out.put("jti", jwt.getId() == null ? "" : jwt.getId());
            return ResponseEntity.ok(out);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "unauthorized"));
        }
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest req) {
        try {
            Jwt jwt = authenticate(req);
            denylist.revoke(jwt.getIssuer().toString(), jwt.getId(), jwt.getExpiresAt());
            int closed = 0;
            if ("close-on-revoke".equals(wsMode)) {
                User user = userMapper.selectByName(jwt.getSubject());
                if (user != null) {
                    WebSocketSession s = onlineUserManager.getSession(user.getUserId());
                    if (s != null && s.isOpen()) {
                        try { s.close(new CloseStatus(4401, "token_revoked")); closed = 1; }
                        catch (IOException ignored) {}
                    }
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("revoked_jti", jwt.getId() == null ? "" : jwt.getId());
            out.put("revocation_timestamp_utc", Instant.now().toString());
            out.put("ws_mode", wsMode);
            out.put("sockets_closed", closed);
            return ResponseEntity.ok(out);
        } catch (Exception e) {
            return ResponseEntity.status(401).body(Map.of("error", "unauthorized"));
        }
    }
}
