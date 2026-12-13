# System B — adopted public app (callicoder demo + our patch)

**Upstream:** https://github.com/callicoder/spring-boot-websocket-chat-demo @ `2b708ddf1074192f5db056895cb1e3c055a546a9`
(Spring Boot 2.5.5, STOMP + SockJS, simple in-memory broker, 5 Java files).
**Upstream has no LICENSE file** → its code is NOT vendored here. `fetch_upstream.ps1`
clones it at the pinned commit into `adopted/upstream/` (gitignored) on each machine;
only our patch (`patch/`) is committed. Cite as `callicoder/...-chat-demo @2b708dd`.

## Why this one (see CANDIDATE_MATRIX.md for all inspected candidates)
Builds on JDK 17 today, runs with **no broker/database**, A→B delivery verified
(STOMP `/app/chat.sendMessage` → `/topic/public`). Downsides stated plainly:
STOMP not raw WS · Boot 2.5.5 (2021) · no license (hence fetch-don't-vendor) ·
upstream trusts client-claimed `sender` (our patch rewrites it to the authenticated user).

## Our patch (identical revocation semantics, STOMP-adapted)
| File | Change |
|---|---|
| `patch/pom.xml` | + spring-boot-starter-web/security/oauth2-resource-server; resources-plugin 3.3.1 (JDK17 fix) |
| `.../config/WebSocketConfig.java` (replaced) | + plain endpoint `/ws-raw` (non-browser clients, headers at upgrade); + inbound channel interceptor registration. Upstream `/ws`+SockJS, `/app` prefix, `/topic` simple broker unchanged |
| `.../lab/LabDenylist.java`, `JtiReplayCache.java` | same jti denylist / proof-replay cache semantics as System A |
| `.../lab/LabSecurityConfig.java` | resource-server JWT (Bearer **and** DPoP schemes), denylist filter, DPoP upgrade filter |
| `.../lab/DpopUpgradeFilter.java` | RFC 9449 proof checked on HTTP upgrade/API/logout in C2 (htm=GET, htu=http://host/ws-raw etc.) |
| `.../lab/StompAuthInterceptor.java` | CONNECT: token validated (same decoder), revoked→reject, user/jti bound to session; SEND: sender rewritten to authenticated user; modes below |
| `.../lab/LabApiController.java` | `GET /api/protected`, `POST /auth/logout` (same responses/semantics as System A) |
| `patch/src/main/resources/application.properties` | `app.jwt.*` from env, `app.ws.mode`, `app.dpop.enabled` |

**STOMP adaptations (documented honestly, DECISIONS ⑪):** identity/denylist at
CONNECT frame (standard STOMP pattern); DPoP proof on HTTP upgrade by non-browser
clients; *close-on-revoke* = reject at next SEND + ERROR (no portable STOMP
session-close API in this stack) — metric is protected-action survival either way.

## Build & run (basics)
```powershell
cd adopted; .\fetch_upstream.ps1; .\apply_patch.ps1
cd upstream; .\mvnw.cmd package -DskipTests          # BUILD SUCCESS verified 13 Dec 2026
# terminal 1: lab issuer (smoke) or Keycloak (study)    terminal 2:
$env:JWT_ISSUER="http://127.0.0.1:18081/realms/lab"; $env:JWT_JWK_SET_URI="http://127.0.0.1:18081/realms/lab/protocol/openid-connect/certs"
$env:DPOP_ENABLED="false"; $env:WS_MODE="baseline"    # C1; true = C2
java -jar target\websocket-demo-0.0.1-SNAPSHOT.jar --server.port=8082
python ..\..\client\scripts\stomp_open_socket_revocation.py --config bearer --runs 1 --cap-seconds 10 --out ..\..\..\data\raw\smoke-stomp-e3.csv
```
Smoke-verified 13 Dec 2026 (lab issuer, n=1 each, 10s cap): baseline C1 survival ≥8.95s
censored (18/18 post-revoke delivered, sender rewritten ✓) · baseline C2/DPoP ≥8.98s
censored · per-message-check 0.0s (rejected at first post-revoke SEND). Same zombie
pattern as System A — replication achieved at smoke scale; study scale = 30 runs × 120s.
