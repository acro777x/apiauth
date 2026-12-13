package com.example.java_chatroom.lab;

import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** jti denylist, identical semantics to Systems A/B: key "{issuer}:{jti}", never store raw tokens. */
@Component
public class LabDenylist {
    private final Map<String, Instant> store = new ConcurrentHashMap<>();

    public void revoke(String issuer, String jti, Instant expiresAt) {
        if (jti == null || jti.isBlank()) return;
        store.put(issuer + ":" + jti, expiresAt);
    }

    public boolean isRevoked(String issuer, String jti) {
        if (jti == null || jti.isBlank()) return false;
        Instant exp = store.get(issuer + ":" + jti);
        if (exp == null) return false;
        if (Instant.now().isAfter(exp)) { store.remove(issuer + ":" + jti); return false; }
        return true;
    }
}
