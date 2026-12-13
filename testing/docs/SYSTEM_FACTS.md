# System facts (Phase 0 sheet) — fill from the REAL repo before coding against it

Run: `python scripts/inspect_app.py <app-dir>` then confirm by reading code.
Do not code experiments before this sheet is filled. (Blueprint §6.1)

## Found on this machine (12 Dec 2026, Ashish's Downloads)
- Existing Spring Boot app repo: **NOT FOUND** in `Downloads/` (no `pom.xml`/`build.gradle` to depth 3).
  → `app/` in this folder is a fresh scaffold of the blueprint design. If the team's real
    app appears, replace/point to it and record commit below; the scaffold then becomes reference only.
- Toolchain: Python 3.14.3 ✅ | Java Temurin 17.0.17 ✅ | git ✅ | Docker ❌ | Maven ❌ | gh CLI ❌
- `environment/capture_env.py` → `environment/manifest.json` records the rest at run time.

## To fill (from real app + Keycloak)
| Item | Value | Verified how |
|---|---|---|
| App repo + commit hash | `[VERIFY]` | `git rev-parse HEAD` |
| Spring Boot / Spring Security version | `[VERIFY]` (VERIFY #2) | pom/build file |
| Keycloak version + DPoP support | `[VERIFY]` (VERIFY #1) | admin console / release notes |
| Protected HTTP endpoint | `/api/protected` in scaffold — confirm real one | code + live TC-01 |
| WS endpoint + protocol | scaffold: raw `/ws` — confirm raw vs STOMP (VERIFY #3) | inspect_app.py |
| WS auth point | scaffold: handshake header (A) / ticket (B) — confirm real flow | code |
| Identity bound to socket | scaffold: user + issuer + jti at handshake | code |
| Per-message authorization? | scaffold baseline: NO (that's E3's measurement) | code + E3 |
| Logout/revocation behaviour | scaffold: own denylist (DECISIONS ③) — test real logout (VERIFY #4) | logout→reuse test |
| Token TTL / proof window | 30 min / 300 s in scaffold — must match issuer | issuer config |
| Denylist store | in-memory scaffold; Redis profile optional | compose |
| Recipient-delivery check | second synthetic user's socket confirms message_id | TC-02/E3 baseline |
| Supervisor / deadline / owners | `[BLOCKER]` see VERIFY.md | written confirmation |

## Authentication sequence (scaffold, Design A)
```
Victim --(token [+ DPoP proof in C2])--> POST/GET /api/protected     (filter: JWT valid? denylisted? DPoP ok?)
Victim --(Upgrade GET /ws + headers)-->  WS handshake                (same filter chain; interceptor binds user/jti)
Victim --(frames)-->                     /ws messages                (baseline: no recheck | per-message-check: denylist | close-on-revoke: closed at logout)
Victim --POST /auth/logout-->            denylist[jti] (+ close sockets in TC-11 mode)
Browser alt (Design B): POST /auth/ticket -> GET /ws?ticket=<single-use,30s>
```
Replace with the real app's sequence once inspected; paper Methods must match reality.

## System B � adopted public app (verified 13 Dec 2026)
- Repo: callicoder/spring-boot-websocket-chat-demo @2b708ddf1074192f5db056895cb1e3c055a546a9 (pinned)
- Stack: Spring Boot 2.5.5, STOMP + SockJS upstream, simple in-memory broker, no DB
- Endpoints after patch: raw STOMP /ws-raw (non-browser), upstream /ws (SockJS, browser UI not used in experiments), GET /api/protected, POST /auth/logout, GET /actuator/health
- Auth points: HTTP upgrade (Bearer/DPoP + proof in C2) -> STOMP CONNECT (token validate + denylist) -> SEND (sender rewrite; per-message denylist in mitigated modes)
- License: upstream NONE (fetch-don't-vendor; patch/ only in this repo). See adopted/README.md + CANDIDATE_MATRIX.md

## System C � gaofangyu Java_chatroom (verified 13 Dec 2026)
- Repo: gaofangyu98-spec/Java_chatroom @157c19e (MIT, vendored adopted/system-c/app)
- Stack: Boot 3.5.8/Java17 raw WS /WebSocketMessage, MyBatis+H2(mem,MySQL mode; table user->users), HttpSession upstream + lab JWT/DPoP handshake interceptor
- Auth points: upgrade header (Bearer/DPoP) -> attributes user+lab_jti -> handler (per-message guard mitigated modes); logout POST /auth/logout denylist+close via OnlineUserManager
- Quirks: duo sessionId returned 0 (link rows use 0); single-device login

## System D � buildswitharpit realtime-chat-app (verified 13 Dec 2026)
- Repo: buildswitharpit/realtime-chat-app @41cac1a (MIT, vendored adopted/system-d/app, tests not vendored)
- Stack: Boot 3.5.16/Java21 STOMP rooms, HS256 JWT at CONNECT + membership per frame, H2 default
- Lab patch: jti at issuance, denylist at CONNECT + mitigated per-frame, POST /lab/logout; no DPoP arm (documented)
- JDK21 portable used locally; CI uses setup-java 21
