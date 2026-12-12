package com.lab.apiauth.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DPoP proof replay cache (blueprint §4.3). Atomic check-and-insert via putIfAbsent,
 * scoped by key thumbprint + proof jti. Entries retained for the full proof acceptance
 * window (+ skew). Lab limitation: unbounded growth bounded by capacity config; eviction
 * pressure must be monitored — if entries can be evicted while still valid, replay
 * protection is void (see CVE caution, VERIFY.md #5). Cache-off is a lab-only profile.
 */
@Component
public class JtiReplayCache {
    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final long windowSeconds;

    public JtiReplayCache(@Value("${app.dpop.proof-window-seconds:300}") long windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    /** @return true if this (jkt,jti) was newly recorded; false if it is a replay. */
    public boolean recordIfAbsent(String jkt, String proofJti) {
        Instant now = Instant.now();
        seen.entrySet().removeIf(e -> e.getValue().isBefore(now.minusSeconds(windowSeconds + 60)));
        return seen.putIfAbsent(jkt + ":" + proofJti, now) == null;
    }
}
