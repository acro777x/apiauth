# Decisions — 10 refinements applied to the blueprint

Source review of `DPoP_WebSocket_Research_Execution_Blueprint.md`. Each item:
decision taken in this scaffold, where it lives, what remains `[VERIFY]`.

## ① Browser / handshake design fork — BOTH implemented, default documented
Browsers cannot set `Authorization`/`DPoP` headers on the WS handshake.
- **Design A (default for experiments):** non-browser Python client sets headers
  at HTTP Upgrade. Clean DPoP-at-upgrade. Limitation: *not* browser behaviour —
  never claim otherwise (Validity #1).
  → `app/.../ws/AuthHandshakeInterceptor.java`, `client/scripts/replay_websocket_handshake.py`
- **Design B (realistic browser pattern):** authenticated HTTP `POST /auth/ticket`
  (Bearer, or DPoP proof in C2) → short-lived single-use ticket → browser opens
  WS with `?ticket=` **once, immediately consumed**. Ticket is *not* the access
  token in a URL long-lived; TTL 30 s, single-use, bound to user+jti.
  → `app/.../api/TicketController.java`, `TicketStore`, interceptor ticket branch.
- `[VERIFY]` Inspect the *real* app first (`scripts/inspect_app.py`): if it uses
  cookies/first-message auth, say so and treat A as lab-only. **Pick one as the
  paper's primary path and document the other as limitation.**

## ② Raw WS vs STOMP — scaffold uses RAW WebSocket
Raw WS handshake is an HTTP GET → passes the Spring Security filter chain → DPoP
filter can validate it. STOMP authenticates at `CONNECT` via `ChannelInterceptor`
and the HTTP filter never sees it.
→ `WsConfig` registers raw `/ws` only. `[VERIFY]` If the real app is STOMP,
validation must be wired into the `ChannelInterceptor` explicitly — do not
assume the HTTP filter covers it. Answer via `inspect_app.py`.

## ③ "Revocation" defined concretely: app-level `jti` denylist
Own `POST /auth/logout` writes `{issuer}:{jti}` (+exp) to denylist (in-memory
default, Redis profile). TTL = token exp. Checked on every HTTP request **and**
(according to mode, ⑨) on WS messages. No Keycloak dependency for revocation.
Never store the raw token. → `security/Denylist*.java`, `api/AuthController.java`
`[VERIFY]` Keycloak logout alone does **not** revoke a self-contained JWT at
the resource server (VERIFY #4: logout→reuse old token test).

## ④ Token-lifetime confound controlled
Access-token TTL **30 min** for E3 (longer than the 120 s cap, ⑤) so survival
is attributable to *no re-check*, not TTL. Expiry tested separately (TC-10).
Same TTL in C1 and C2. → `application.yml: app.token.ttl-minutes=30` (mirror in Keycloak/lab issuer).

## ⑤ Observation window capped: 120 s, right-censoring reported
Uncapped E3 is infeasible (could be hours/run). Cap 120 s after revocation.
Result reported as e.g. `survival ≥120s in 12/15 runs (censored)`.
→ `client/scripts/open_socket_revocation.py --cap-seconds 120`
Time budget then ≈ E1+E2 ~7 min, E3-capped ~2.3 h, E4 ~10 min.

## ⑥ Message rate = measurement resolution
E3 sender fixed at **2 msg/s → resolution ±0.5 s**. Never report finer precision.
Recorded per-run in CSV (`message_rate_hz`). → E3 script constant.

## ⑦ `htu` ambiguity decided: `http(s)://host/path`
RFC 9449 `htu` = HTTP target URI; `ws://` vs `http://` for an upgrade is
ambiguous. **Decision: client+server use `http://<host>:<port>/ws`** (the HTTP
scheme of the Upgrade request). Documented here — a reviewer will ask.
→ server normalises incoming `htu` by stripping query/fragment and mapping
`ws→http, wss→https` before compare; client always sends `http://...`.
`[VERIFY]` If Spring/Keycloak DPoP validator expects literal `ws://`, adjust
*both* sides together and update this file + paper methods.

## ⑧ E3 threat model sharpened
E3 actor = **the revoked user's own socket** (logged-out user / admin-revoked
account continuing to send). No attacker-key needed, no extra capabilities.
State exactly this in the paper's threat model (§3 of blueprint).

## ⑨ Two mitigations compared (cheap, real contribution)
`app.ws.mode` ∈ `baseline` (measure real behaviour first — no new feature),
`close-on-revoke` (TC-11: logout/revoke closes user's sockets), `per-message-check`
(each message re-checks denylist), `periodic-check` (added 13 Dec, LAB_MANUAL Step 33:
server re-checks denylist every `app.ws.periodic-seconds` (default 5) per socket and
closes revoked sockets — tunable window-vs-cost point). Comparing mitigations gives
security-vs-latency trade-off. → `ws/ChatWebSocketHandler.java`, `ws/SocketRegistry.java`

## ⑩ Fallback gate: 27 December
If C2 is not *genuinely* validating proofs (not just returning 200s) by 27 Dec:
- **Fallback A (recommended):** drop C2. Paper = *"Revocation survival in a
  bearer-JWT WebSocket application: measurement and two mitigations"* —
  C1 + close-on-revoke + per-message-check. Still complete, still novel numbers.
- **Fallback B:** systematic review (4 tracks) + C1 baseline case study.
Decide **at the gate**, not 30 Dec. Owner + date recorded in `reports/run-notes.md`.

## ⑪ Two systems (adopted 13 Dec 2026, Ashish decision)
- **System A (internal):** our raw-WS `app/` — full E1–E6 grid.
- **System B (adopted public):** `callicoder/spring-boot-websocket-chat-demo@2b708dd`
  (STOMP) + our identical-semantics patch (fetch-pinned, patch-only in repo — upstream
  has no LICENSE). See `adopted/README.md` + `adopted/CANDIDATE_MATRIX.md`.
  This kills the "you built the bug you found" objection: TC-09/E3 replicates on B.
- **STOMP adaptation (honest):** DPoP proof on HTTP upgrade (non-browser), identity +
  denylist at CONNECT, sender rewritten to authenticated user, close-on-revoke =
  reject-at-next-SEND. Raw-WS preference remains for System A.
- Name note: user is **Ashish Kumar** (confirmed 13 Dec 2026). "Angel/Angel Tambi" in
  the source chat/blueprint was the other AI's hallucination; removed from our docs.
  Deadline: **31 Dec 2026 full-paper submission** (confirmed by Ashish).

## ⑫ Four systems portfolio (13 Dec 2026)
- **A internal** raw WS (full E1–E6 grid) · **B callicoder** STOMP old (replication) ·
  **C gaofangyu** raw WS modern MIT (replication, H2) · **D buildswitharpit** STOMP modern
  MIT/JDK21 (replication, Bearer-only — no DPoP arm, documented).
- Study allocation: A = 100/100/30/30 trials; B/C/D = TC-09/E3 replication (~5 runs smoke-scale
  evidence already n=1 each; study replication 30 runs @120s only if time permits — state scope honestly).
- Every step from now on is appended to `docs/LAB_MANUAL.md` in the same session (Step template §6 there).

---
### Also applied
- DPoP server checks (all mandatory): `typ=dpop+jwt`, alg allowlist (ES256),
  public `jwk` only, signature valid, `htm` match, `htu` match (⑦), `iat`
  within window (default 300 s incl. skew), `ath` == SHA-256 hash of presented
  access token, **`cnf.jkt` == thumbprint(proof `jwk`)**, `jti` replay cache.
  → `security/DpopProofFilter.java` (manual, since Spring native DPoP support
  for the pinned version is `[VERIFY]` — see VERIFY.md #2).
- Denylist / proof cache key format, TTL, outage behaviour documented in code + config.
- Wilson CI, denominators, exclusions, UTC + monotonic clocks, secret redaction.
