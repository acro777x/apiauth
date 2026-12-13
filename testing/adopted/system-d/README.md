# System D — adopted buildswitharpit realtime-chat-app (modern STOMP)

Upstream: https://github.com/buildswitharpit/realtime-chat-app @ `41cac1a` (MIT,
vendored in `app/` with lab modifications — see ATTRIBUTION.md). Boot 3.5.16 /
**Java 21**, STOMP rooms (DIRECT 1:1 tested), JWT (HS256, upstream-issued) validated
at CONNECT with per-frame room-membership checks, H2 in-memory by default.

## Run (basics)
```powershell
# needs JDK 21 + Maven (CI: setup-java 21). Build:
mvn -f adopted\system-d\app\pom.xml package -Dmaven.test.skip=true
$env:WS_MODE="baseline"   # baseline | per-message-check | close-on-revoke
java -jar adopted\system-d\app\target\realtime-chat-app.jar --server.port=18087
# from client/:
python scripts\realtime_open_socket_revocation.py --runs 1 --cap-seconds 10 --out ..\data\raw\smoke-realtime-e3.csv
```
Flow per run: register/login alice+bob (upstream REST, own HS256 tokens) → create
DIRECT room → STOMP over `/ws/websocket` with Bearer at CONNECT → 10 baseline msgs
→ `POST /lab/logout` (access-jti denylist) → keep sending 2/s to cap.
Override the committed default JWT secret via `APP_JWT_SECRET`... (upstream reads
`app.jwt.secret` from application.yml literal; lab runs stay on loopback only).

## Smoke-verified 13 Dec 2026 (n=1 each, 10s cap — NOT paper data)
- Patched build SUCCESS on portable JDK 21.0.13.1 + Maven 3.9.11
- Baseline: survival **≥8.999s censored** (10/10 baseline delivered to room topic)
- Per-message-check: **0.0s** (first post-revoke SEND rejected with ERROR frame)
Fourth independent replication of the zombie gap (modern STOMP + real CONNECT auth).
DPoP arm not run on D (limitation stated in paper).
