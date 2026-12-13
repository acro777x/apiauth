# System C — adopted gaofangyu Java_chatroom (raw WebSocket, modern)

Upstream: https://github.com/gaofangyu98-spec/Java_chatroom @ `157c19e` (MIT, vendored
in `app/` with lab modifications — see ATTRIBUTION.md). Boot 3.5.8 / Java 17,
raw `TextWebSocketHandler` at `/WebSocketMessage`, private+group A→B via
`OnlineUserManager` (userId → session), MyBatis persistence swapped MySQL → H2.

## Run (basics)
```powershell
# terminal 1: lab issuer (smoke) on 18081:  python ..\..\tools\lab_issuer.py --port 18081   (from client venv)
# terminal 2:
$env:JWT_ISSUER="http://127.0.0.1:18081/realms/lab"; $env:DPOP_ENABLED="false"; $env:WS_MODE="baseline"
# build once: mvn -f adopted\system-c\app\pom.xml package -DskipTests   (JDK17 + Maven; CI does this)
java -jar adopted\system-c\app\target\Java_chatroom-0.0.1-SNAPSHOT.jar --server.port=18086
# terminal 3 (from client/):
python scripts\gao_open_socket_revocation.py --config bearer --runs 1 --cap-seconds 10 --out ..\data\raw\smoke-gao-e3.csv
```
Flow per run: register victim/recipient (upstream REST) → login → create duo session
→ WS with JWT (Bearer, or DPoP proof in C2) headers → 10 baseline msgs → `POST /auth/logout`
(lab jti denylist; close-on-revoke also closes socket) → keep sending 2/s to cap.

## Smoke-verified 13 Dec 2026 (lab issuer, n=1 each, 10s cap — NOT paper data)
- Upstream+H2 acceptance: register/login/duo-session/WS A→B **PASS**
- Patched C1 baseline: survival **≥9.0s censored** · C2 (DPoP) baseline: **≥8.978s censored**
- Patched close-on-revoke (C1): **0.0s** (socket closed at logout)
Same zombie pattern as Systems A/B — third independent replication (raw-WS, modern stack).
Study scale: TC-09 module = 30 runs/systems at 120s cap for A; ~5 runs each for B/C/D replication.
