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
Subagent raw-WS search (completed after adoption, inspected via raw files, not
locally run): **rsatrio/WebRTC-Signaling-Server** (raw TextWebSocketHandler, MIT,
no broker — but WebRTC signaling payloads, no chat client, sessionMap leak bugs,
2022/Java8) and **SihenZhang/spring-boot-websocket-chat** (JSR-356 broadcast, MIT,
Boot 2.4, 2021, no auth) pass R1–R4 on paper; **yuting1234567/my-online-chat**
(Boot 3.5.6/Java17, raw handler + JWT handshake interceptor, private+broadcast)
is technically strongest but has **no license + requires MySQL**. None beats the
verified-runnable callicoder for the Dec-31 schedule. Future **System C** (TC-09
replication only, stretch): rsatrio (raw-WS diversity) — adopt only if time after
E1–E4 study runs; yuting only if license/MySQL constraints are waived by supervisor.
