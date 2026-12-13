package com.chatapp.lab;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Access-token jti denylist (LAB PATCH, System D): same semantics as Systems A/B/C.
 *  Upstream logout revokes only the refresh token; this denylist revokes the
 *  still-valid access token (jti) checked at STOMP CONNECT and (mitigated modes) per frame. */
@Component
public class LabDenylist {
    private final Map<String, Instant> store = new ConcurrentHashMap<>();

    public void revoke(String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank()) return;
        store.put(jti, expiresAt);
    }

    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) return false;
        Instant exp = store.get(jti);
        if (exp == null) return false;
        if (Instant.now().isAfter(exp)) { store.remove(jti); return false; }
        return true;
    }
}
