# Adopted-app search — candidate matrix (inspected/cloned locally, 13 Dec 2026)

Method: GitHub API search + shallow clones + `scripts/inspect_app.py` + build/run
acceptance where promising. One search subagent (JWT-focused) independently found
**no raw-WebSocket candidate**; my own clones agree: public Spring Boot chat demos
are overwhelmingly STOMP. R1–R8 = chat Msg 78 requirements.

| Candidate | Protocol | Broker/DB to run | License | Verdict |
|---|---|---|---|---|
| **callicoder/spring-boot-websocket-chat-demo** @2b708dd | STOMP+SockJS, 5 Java files | none (simple in-memory broker) | **none in repo** | **ADOPTED (System B)** — builds on JDK17 (SB2.5.5), A→B delivery verified, patch-overlay model (fetch pinned, don't vendor) |
| amrkhaledccd/One-to-One-WebSockets-Chat | multi-service (auth+chat+ws) | DBs/services | none seen | Reject: 3-module microservice, heavy |
| engripaye/private-chat-application | STOMP | MongoDB required | none | Reject: DB-required, no auth |
| ArturShatailo/chat-with-registration… | STOMP + form login | DB-backed registration/email | none | Reject: STOMP+heavy auth flow, nickname rooms |
| Morteza363831/spring-boot-chat-messenger @9006525 | STOMP, 4 modules CQRS | Kafka compose | Apache-2.0 | Reject: Kafka/multi-module overkill for 7 days |
| RawSanj/spring-redis-websocket @2984862 | reactive WS | Redis required, **Java 25 + Boot 4** | Apache-2.0 | Reject: toolchain (local JDK17) + Redis + WebFlux (servlet filters don't apply) |
| codej99/websocket-chat-server | STOMP + JWT at CONNECT | JWT secret config | none | Reject: old (2020), Gradle, STOMP |
| L1nkWave/Chat @3b998fe | **raw WS** + JWT handshake | **7 services**: Eureka, gateway, Postgres, Mongo, Redis | MIT | Reject: microservice sprawl (fails minimal-deps R7) despite raw+MIT |
| pisces-hub/muchat @64334bf | custom IM (HTTP/TCP/WS modules) | multi-module IM + admin UI | Apache-2.0 | Reject: not Spring WebSocketHandler model; huge |
| Yahia995/social-chat-api (subagent) | STOMP, JWT+revocation at CONNECT | **MySQL required** | MIT | Reject: DB-required social platform |
| trung-kieen/loci-chat (subagent) | STOMP, Keycloak at CONNECT | RabbitMQ relay default, Postgres, external Keycloak | Apache-2.0 | Reject: hexagonal 965-file system |
| internal app (ours, `../app`) | **raw WS** | none | ours | **System A** — full E1–E6 grid; self-built validity risk mitigated by System B replication |

## Decision (DECISIONS ⑪)
Two systems, one semantics: **System A** internal raw-WS app (full grid) +
**System B** adopted public callicoder STOMP app (TC-09/E3 replication + controls
parity). STOMP adaptation, stated honestly: DPoP proof validated on the HTTP
upgrade (non-browser clients), identity+denylist at STOMP CONNECT, sender rewritten
to authenticated user, close-on-revoke = reject-at-next-SEND (no portable STOMP
session-close API in this stack; protected-action survival is the metric).
Smoke (13 Dec, lab issuer, n=1 each): B-baseline C1 ≥8.95s censored @10s cap,
B-baseline C2 (DPoP) ≥8.98s censored, B per-message-check 0.0s — same pattern as A.
Round 2 (13 Dec, Chrome/GitHub + clones + 3 subagents — see LAB_MANUAL Steps 21–25):
- **rsatrio/WebRTC-Signaling-Server** (raw, MIT): built + A→B signaling relay PASS
  locally, then **REJECTED on semantics** — chat is P2P WebRTC data-channel; closing
  the signaling socket does not revoke chat. Not a chat test-bed.
- **SihenZhang/spring-boot-websocket-chat** (JSR-356, MIT): **REJECTED** — does not
  build on JDK17 today (webjars tailwindcss version-range conflict; removing webjars
  still failed compile in temp copy), broadcast-only, anonymous identity.
- **JayaramachandranAugustin/ChatApplication + MatthewVita/spring-boot-private-chat**
  (cloned): both STOMP, Java 8, Boot 2.6/2.0, no license. Reject.
- **gaofangyu98-spec/Java_chatroom @157c19e** (raw TextWebSocketHandler, private+group,
  Boot 3.5.8/Java17, **MIT**): **ADOPTED as System C** — MySQL→H2 swap + lab patch,
  smoke: C1 ≥9.0s / C2 ≥8.978s censored @10s, close-on-revoke 0.0s. Vendored (MIT).
- **buildswitharpit/realtime-chat-app @41cac1a** (STOMP rooms, CONNECT JWT + membership,
  H2 default, Boot 3.5.16/**Java 21**, **MIT**, upstream 45 tests pass per subagent):
  **ADOPTED as System D** — jti denylist patch, smoke: baseline ≥8.999s censored,
  per-message-check 0.0s. Vendored (MIT), DPoP arm not run on D (documented).
- **yuting1234567/my-online-chat** stays license-gated reference only (no LICENSE + MySQL;
  gaofangyu covers the same modern-raw niche legally). Subagent modern-STOMP search
  was still running at packaging time; its result, if it beats System D, is a future swap candidate.
