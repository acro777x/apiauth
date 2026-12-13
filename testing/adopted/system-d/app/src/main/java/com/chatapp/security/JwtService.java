package com.chatapp.security;

import com.chatapp.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * Signs and validates the short-lived JWT access token (HS256, via jjwt). Refresh
 * tokens are a separate, opaque, database-backed concept handled by
 * {@link TokenHasher} + {@code RefreshTokenRepository} -- they are never JWTs
 * themselves, which is what allows them to be individually revoked. The access token
 * embeds both {@code uid} and {@code username} so that both the REST
 * {@link JwtAuthenticationFilter} and the WebSocket
 * {@code com.chatapp.ws.StompAuthChannelInterceptor} can build a full
 * {@link UserPrincipal} (including the chat display name) without an extra DB lookup on
 * every request/frame.
 */
@Component
public class JwtService {

    private final SecretKey key;
    private final long accessTokenExpirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-expiration-ms:900000}") long accessTokenExpirationMs) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessTokenExpirationMs = accessTokenExpirationMs;
    }

    public long getAccessTokenExpirationMs() {
        return accessTokenExpirationMs;
    }

    public String generateAccessToken(User user) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + accessTokenExpirationMs);
        return Jwts.builder()
                .id(java.util.UUID.randomUUID().toString())
                .subject(user.getEmail())
                .claim("uid", user.getId())
                .claim("username", user.getUsername())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    /**
     * Validates signature and expiration and returns the decoded principal, or
     * {@code null} if the token is missing, malformed, expired, or has a bad
     * signature. Deliberately does not throw: on the REST path, an invalid bearer
     * token should fall through to "unauthenticated" rather than blow up the filter
     * chain; on the WebSocket path, the caller (the STOMP interceptor) turns a
     * {@code null} result into an explicit rejection of the CONNECT frame.
     */
    public UserPrincipal parseAndValidate(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Long userId = claims.get("uid", Integer.class) != null
                    ? claims.get("uid", Integer.class).longValue()
                    : claims.get("uid", Long.class);
            String email = claims.getSubject();
            String username = claims.get("username", String.class);
            return new UserPrincipal(userId, email, username, claims.getId());
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }
}
