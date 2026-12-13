package com.example.websocketdemo.lab;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** DPoP proof jti replay cache: atomic check-and-insert scoped by thumbprint + jti. */
@Component
public class JtiReplayCache {
    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final long windowSeconds;

    public JtiReplayCache(@Value("${app.dpop.proof-window-seconds:300}") long windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    public boolean recordIfAbsent(String jkt, String proofJti) {
        Instant now = Instant.now();
        seen.entrySet().removeIf(e -> e.getValue().isBefore(now.minusSeconds(windowSeconds + 60)));
        return seen.putIfAbsent(jkt + ":" + proofJti, now) == null;
    }
}
