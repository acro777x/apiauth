package com.example.java_chatroom.lab;

import com.example.java_chatroom.model.User;
import com.example.java_chatroom.model.UserMapper;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * Lab JWT/DPoP handshake interceptor (runs AFTER upstream HttpSessionHandshakeInterceptor).
 * - No Authorization header: pass through (upstream browser session flow unchanged).
 * - Bearer/DPoP header present: token validated by JwtDecoder; revoked -> reject handshake;
 *   DB user (by token sub=username) stored as session attribute "user" (the exact object
 *   upstream WebSocketAPI expects) + lab_jti/lab_issuer for denylist checks.
 * - DPoP scheme in C2 (app.dpop.enabled): "DPoP" proof header validated (htm=GET,
 *   htu=http://host/WebSocketMessage) before accepting.
 */
@Component
public class LabJwtHandshakeInterceptor implements HandshakeInterceptor {

    @Resource private UserMapper userMapper;
    private final JwtDecoder jwtDecoder;
    private final LabDenylist denylist;
    private final LabDpopValidator dpopValidator;
    private final boolean dpopEnabled;

    public LabJwtHandshakeInterceptor(JwtDecoder labJwtDecoder, LabDenylist denylist, LabDpopValidator dpopValidator,
                                      @Value("${app.dpop.enabled:false}") boolean dpopEnabled) {
        this.jwtDecoder = labJwtDecoder;
        this.denylist = denylist;
        this.dpopValidator = dpopValidator;
        this.dpopEnabled = dpopEnabled;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        String auth = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (auth == null) return true; // upstream HttpSession flow
        boolean isDpop = auth.startsWith("DPoP ");
        String token = isDpop ? auth.substring(5).trim()
                : auth.startsWith("Bearer ") ? auth.substring(7).trim() : null;
        if (token == null) { response.setStatusCode(HttpStatus.UNAUTHORIZED); return false; }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            if (denylist.isRevoked(jwt.getIssuer().toString(), jwt.getId())) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            if (isDpop || dpopEnabled) {
                if (!isDpop) { response.setStatusCode(HttpStatus.UNAUTHORIZED); return false; }
                String proof = request.getHeaders().getFirst("DPoP");
                String htu = expectedHtu(request);
                dpopValidator.validate(jwt, token, proof, "GET", htu);
            }
            User user = userMapper.selectByName(jwt.getSubject());
            if (user == null) { response.setStatusCode(HttpStatus.UNAUTHORIZED); return false; }
            attributes.put("user", user);
            attributes.put("lab_jti", jwt.getId());
            attributes.put("lab_issuer", jwt.getIssuer().toString());
            return true;
        } catch (Exception e) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
    }

    private String expectedHtu(ServerHttpRequest request) {
        if (request instanceof ServletServerHttpRequest) {
            HttpServletRequest req = ((ServletServerHttpRequest) request).getServletRequest();
            String path = req.getRequestURI();
            int semi = path.indexOf(';');
            if (semi >= 0) path = path.substring(0, semi);
            return LabDpopValidator.normaliseHtu(req.getScheme() + "://" + req.getHeader("Host") + path);
        }
        return LabDpopValidator.normaliseHtu(request.getURI().toString());
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {}
}
