package com.lab.apiauth.security;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Application-level revocation denylist (DECISIONS ③).
 * Key: "{issuer}:{jti}". Value: expiry instant (token exp). Entries past expiry are evicted lazily.
 * Never store the raw access token. Single-replica in-memory is sufficient for the core study;
 * a Redis profile must keep the exact same key/TTL semantics if used.
 */
public interface Denylist {
    void revoke(String issuer, String jti, Instant expiresAt, String reason);
    boolean isRevoked(String issuer, String jti);
}

class InMemoryDenylist implements Denylist {
    private final Map<String, Instant> store = new ConcurrentHashMap<>();

    @Override
    public void revoke(String issuer, String jti, Instant expiresAt, String reason) {
        if (jti == null || jti.isBlank()) return;
        store.put(issuer + ":" + jti, expiresAt);
    }

    @Override
    public boolean isRevoked(String issuer, String jti) {
        if (jti == null || jti.isBlank()) return false;
        Instant exp = store.get(issuer + ":" + jti);
        if (exp == null) return false;
        if (Instant.now().isAfter(exp)) {
            store.remove(issuer + ":" + jti);
            return false; // token expired anyway; expiry check rejects it
        }
        return true;
    }
}
