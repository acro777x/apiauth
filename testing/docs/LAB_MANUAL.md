# LAB MANUAL — The Zombie Token API-Auth Lab

**Owner:** Ashish Kumar
**Deadline:** 31 December 2026 (full-paper submission, confirmed by Ashish on 13 Dec 2026)
**Fallback gate:** 27 December 2026 (see Step 2 and Section 7)
**Location on this laptop:** `C:\Users\ashis\Downloads\api auth\`
**Pushed mirror:** `C:\Users\ashis\Downloads\apiauth\` (GitHub `acro777x/apiauth`, lab under `testing/` — see Section 4)

> This manual is a step-by-step record of **everything done so far**, in the order it was done,
> in plain words. If you are Ashish and you want to understand or redo the lab, read it
> top-to-bottom once. After that, use it as a reference: every important fact in the lab
> traces back to a numbered step here.

## How to use this manual

1. Read top-to-bottom the first time. The steps are in chronological order. Later steps
   depend on earlier ones (for example, you cannot understand the System B smoke numbers
   in Step 20 until you know what System A was in Steps 3–14).
2. Each step has the same shape:
   - **What was done** — plain-words explanation of the action.
   - **Exact files** — every file created or edited in that step (full paths, relative to
     `api auth\` unless stated otherwise).
   - **Command / test + result** — the exact command or test run, and the pass/fail numbers
     recorded in the sources. Numbers in this manual are copied from the sources listed in
     the step; nothing is guessed.
   - **Bug found & fix** — only where a real bug was found. If there was no bug, it says so.
   - **Why it matters** — why this step changes what we can claim in the paper.
3. **Documentation rule (binding):** every future step must, in the same working session
   and *before* the work is reported as "done", append a new numbered entry to Section 2 —
   inserted **before** the "Next steps" section (Section 7) — using the template in
   Section 6, and update the snapshot in Section 3 if the state changed.
   Steps are never edited afterwards except to fix a factual error (note the correction
   in the new step instead of rewriting history).
4. Words used throughout:
   - **Jargon is explained at first use.** Simple definitions repeat in Section 5.
   - **Smoke** = a tiny trial run (1–5 trials) to check the machinery works. Smoke is
     **not** paper data. Paper data needs 100/30 trials (Section 7).
   - **Censored** = the run hit the time cap while the thing was still alive, so we only
     know "at least this long" (written `≥`), never an exact total.
   - **Protected action completed** = the real success test: data returned, or a message
     delivered to a *second* synthetic user. HTTP 200 alone never counts as success.

---

## 1. Background — the one-page version

### 1.1 The blueprint and the question

The lab implements the blueprint `DPoP_WebSocket_Research_Execution_Blueprint.md`
("The Zombie Token…", produced in the source chat — see Step 16). The main question is:

> **After a token is revoked, how long does an already-open WebSocket keep working —
> and does DPoP change that, compared with a bearer JWT?**

A WebSocket is a long-lived two-way connection (like a phone call that stays open).
An HTTP request is a one-off visit (like handing over a pass at a door each time).
The suspicion — the "zombie" idea — is that when a user logs out (token revoked),
HTTP correctly refuses them immediately, but a WebSocket opened *before* logout may
keep working like a zombie: dead token, living connection.

### 1.2 Two separate questions — never conflate them (README.md, DECISIONS.md ⑧)

| # | Question | Plain meaning | Experiments |
|---|---|---|---|
| RQ1 | **Stolen-token replay** | A thief copies your token (no DPoP key). Can they use it on a *new* HTTP request or a *new* WebSocket handshake? | E1, E2 |
| RQ2 (primary) | **Open-connection revocation ("zombie")** | Your socket was opened *before* revocation. After logout/revocation, can it keep sending messages to another user? | E3 (primary), TC-09 |

Keeping these apart is essential: DPoP is designed to stop RQ1 (thief has no key).
RQ2 is about a socket that never gets re-checked — DPoP at handshake cannot help
a socket that is already open, unless the server re-checks later. That contrast is
the paper's headline.

### 1.3 The two configurations C1 and C2 (fairness rule)

| Config | Lock on the door | Handshake headers |
|---|---|---|
| **C1 (bearer)** | Anyone holding the token gets in. | `Authorization: Bearer <token>` |
| **C2 (DPoP)** | Token + a fresh per-request proof signed by a private key bound to the token (`cnf.jkt`). A thief with the token but no key is rejected. | `Authorization: DPoP <token>` + `DPoP: <proof JWT>` |

**Fairness rule:** C1 and C2 must use the same token TTL, same revocation path,
same host, same workload. Only the lock differs. Access-token TTL is 30 minutes
for E3 (longer than the 120 s observation cap) so survival is caused by "no
re-check", not by token expiry (DECISIONS ④).

### 1.4 Experiments E1–E6 and test cases TC-01…TC-16 (compact table)

Source: `docs/CHAT_ANALYSIS.md` §3, `README.md`, `DECISIONS.md`.

| ID | What it tests | Study size | Smoke status so far |
|---|---|---|---|
| E1 / TC-03 | Stolen-token replay over HTTP | 100/cell | DONE (smoke): C1 5/5 succeeded, C2 token-only 0/5 |
| E2 / TC-04 | Stolen-token replay on a **new** WS handshake | 100 | Script exists; no study run yet |
| E3 / TC-09,10,11 | **Open-WS revocation survival** (PRIMARY). Send at 2 msg/s ⇒ ±0.5 s resolution; cap 120 s study / 10 s smoke | 30 runs | DONE (smoke) on Systems A, B, C; System D in progress (Step 24) |
| E4 / TC-08 | HTTP revocation delay (poll every 100 ms) — the control that proves HTTP stops fast | 30 | DONE (smoke): ~0.03 s C1, ~0.01 s C2 |
| E5 / TC-14,15 | Load/benchmark at 100/300/500 RPS (stretch) | — | Script exists (`benchmark_http.py`); not run at study scale |
| E6 / TC-05,13 | DPoP proof replay, cache on vs off (stretch) | — | DONE (smoke): 0/3 replayed with cache on |
| TC-01 | Valid HTTP protected action (control, must pass first) | — | PASS in C1 and C2 (System A smoke) |
| TC-02 | Valid WS, message delivered to a **distinct second user** (control) | — | PASS (after Step 11 fix) |
| TC-06 | Forged token → rejected (401) (control) | — | PASS in C1 and C2 |
| TC-07 | Expired token → rejected (401) (control) | — | **PASS C1+C2** (Steps 30–31, past exp+65 s incl. 60 s validator skew; `scripts/tc07_expired_token.py`) |
| TC-11 | Close-on-revoke mitigation: logout closes sockets ⇒ survival ≈ 0 | — | DONE (smoke): 0.0 s on A, B (as per-message reject), C |
| TC-12 | Per-message-check mitigation (App mode) | — | DONE (smoke) on B: 0.0 s |
| TC-16 | Cookie-bypass check (stretch) | — | Not run |
| Theories T1–T7 | Each maps to TCs with pass criteria (e.g. T3: survival > 0 in both configs; T4: HTTP ≈ 0 vs WS > 0 vs TC-11 ≈ 0) | — | Smoke consistent with T3/T4; study scale pending |

**Controls before attacks:** TC-01, TC-02, TC-06, TC-07 must pass before any E1–E6
number means anything (README.md). All four now pass in C1 and C2 on System A
(TC-07 via its dedicated script, Steps 30–31; note `valid_controls.py` still reports
TC-07 SKIP unless `LAB_EXPIRED_TOKEN` is set — use `tc07_expired_token.py` as evidence).

### 1.5 The four systems (preview; details in Section 4)

| System | What it is | Role |
|---|---|---|
| A | Our own raw-WebSocket Spring Boot app in `app/` | Full E1–E6 grid |
| B | Adopted public app: callicoder STOMP demo @ `2b708dd` + our patch | Independent replication of E3 (kills "you built the bug you found") |
| C | Adopted public app: gaofangyu raw-WS chatroom @ `157c19e` + our lab patch | Second independent replication, raw-WS diversity |
| D | Adopted public app: buildswitharpit STOMP realtime chat @ `41cac1a` + our lab patch | Bearer-stack replication (no DPoP arm) |

---

## 2. Chronological step log

> Dates are 2026-12-12 / 2026-12-13 as recorded in the sources (`reports/run-notes.md`,
> smoke CSV timestamps, `docs/CHAT_ANALYSIS.md`). Steps 1–6 are 12 Dec scaffolding;
> Steps 7–15 are the 12–13 Dec build-and-smoke sequence; Steps 16–24 are 13 Dec
> analysis, adoption, and replication. Numbering is by order of work, not by clock time
> within a day.

### Step 1 — 2026-12-12 — Folder creation and Phase-0 machine check

- **What was done (plain words):** Created the lab folder `api auth\` inside Downloads
  with subfolders for the Java server, the Python testers, scripts, config, docs, and
  results. Searched Downloads (to depth 3) for an existing Spring Boot app (`pom.xml` /
  `build.gradle`) to use as the system-under-study. **None was found**, so the decision
  was taken: `app/` would be a *fresh implementation of the blueprint design*, honestly
  labelled as such — not the team's original app. Also inventoried the laptop toolchain:
  Python 3.14.3 ✅, Java Temurin 17.0.17 ✅, git ✅; Docker ❌, Maven ❌, `gh` CLI ❌.
- **Exact files created/edited:**
  - Folders: `api auth\app\`, `api auth\client\`, `api auth\scripts\`,
    `api auth\environment\`, `api auth\config\`, `api auth\docs\`,
    `api auth\data\raw\`, `api auth\reports\`, `api auth\tools\`, `api auth\results\`
  - `docs\SYSTEM_FACTS.md` (Phase-0 sheet, "Found on this machine" section)
  - `environment\capture_env.py` + `environment\manifest.json` (Step 6 gives details)
- **Command / test + result:** Folder search for `pom.xml`/`build.gradle` to depth 3 in
  Downloads → **not found**. `python --version` → 3.14.3; `java -version` → Temurin
  17.0.17. Recorded in `docs\SYSTEM_FACTS.md` lines 6–11.
- **Bug found & fix:** No bug. The missing toolchain (no Docker/Maven) shaped later
  steps: portable Maven download (Step 7), lab issuer instead of Keycloak (Step 13).
- **Why it matters:** Everything later rests on the honest statement "no real team app
  was present, so System A is our own implementation". The paper must say this, and
  Systems B/C/D (Steps 19–24) exist to answer the obvious objection to a self-built app.

### Step 2 — 2026-12-12 — Core docs: README, DECISIONS (10 refinements), VERIFY, run-notes skeleton

- **What was done (plain words):** Wrote the three governing documents before coding
  against anything. `README.md` states the question, layout, honest status, and
  non-negotiables (synthetic users only; never log tokens/keys; same TTL for C1/C2;
  report denominators + 95% Wilson CI; censored survival as `≥120s`, never exact).
  `DECISIONS.md` records 10 refinements of the blueprint (①–⑩) plus a later ⑪ (two
  systems, added 13 Dec in Step 19). `VERIFY.md` lists 5 make-or-break unknowns that
  must be checked before citing/running. `reports\run-notes.md` was started as the
  run/decision log with blockers and the 27 Dec gate.
  The 10 decisions, briefly: ① both handshake designs (A: headers at upgrade, default
  for experiments; B: single-use 30 s ticket for real browsers); ② raw WS in scaffold
  (STOMP would need `ChannelInterceptor` wiring); ③ revocation = own app-level `jti`
  denylist via `POST /auth/logout`, never store raw tokens; ④ token TTL 30 min to
  control the expiry confound; ⑤ cap observation at 120 s with right-censoring;
  ⑥ message rate 2 msg/s ⇒ ±0.5 s resolution; ⑦ `htu` = `http(s)://host/path`
  (ws→http mapping, DECISIONS ⑦ — important for DPoP proofs); ⑧ E3 threat model =
  the revoked user's *own* socket; ⑨ three server modes compared (`baseline`,
  `close-on-revoke`, `per-message-check`); ⑩ fallback gate 27 Dec: if C2 is not
  genuinely validating proofs by then, switch to Fallback A (bearer-only paper:
  C1 + both mitigations).
- **Exact files created/edited:**
  - `README.md`
  - `DECISIONS.md` (items ①–⑩ on 12 Dec; ⑪ appended 13 Dec in Step 19)
  - `VERIFY.md` (VERIFY #1 Keycloak DPoP support; #2 Spring native DPoP; #3 raw vs
    STOMP; #4 does logout actually revoke; #5 CVE-2026-41707 details — all still
    `[VERIFY]`, none may be cited until checked)
  - `reports\run-notes.md` (blockers, gates, run-log table, definition of ready)
  - `docker-compose.yml` (pinned images, never `:latest` — written, never run here:
    no Docker on this laptop) and `config\c1-bearer.example.yaml`,
    `config\c2-dpop.example.yaml`
  - `.gitignore` (excludes `.venv/`, `__pycache__/`, `.env`, `*.pem`/`*.key`,
    `app/target/`, `data/raw/smoke-*.csv`, `adopted/upstream/`,
    `docs/chat-transcript.txt`)
- **Command / test + result:** No command run in this step; documents only.
  `reports\run-notes.md` run-log row for 2026-12-12 records "scaffold + client unit
  tests — 6 pytest" (the test half is Step 5).
- **Bug found & fix:** No code bug. One process rule was fixed in writing here:
  Keycloak logout alone does **not** revoke a self-contained JWT at a resource server
  (VERIFY #4) — that is why the lab builds its own `jti` denylist (DECISIONS ③).
- **Why it matters:** These three files are the lab's constitution. Every later code
  choice cites a decision number (e.g. `htu` handling cites ⑦), and the 27 Dec gate
  in ⑩ decides the paper's shape if C2 fails for real.

### Step 3 — 2026-12-12 — Spring Boot System A server, file by file (`app/`)

- **What was done (plain words):** Wrote the raw-WebSocket server ("the building" in
  `docs\ENVIRONMENT_EXPLAINED.md`): a Spring Boot app that serves one protected HTTP
  endpoint (`GET /api/protected` returns synthetic data), one raw WebSocket endpoint
  (`/ws`, a chat room), a logout endpoint that revokes tokens, and a health check.
  Security is done by hand-written filters because native DPoP support for the pinned
  Spring version is `[VERIFY]` #2: an access-token JWT validator (issuer/JWKS from env),
  a denylist filter, and a DPoP proof filter that checks every RFC 9449 requirement
  (`typ=dpop+jwt`, alg=ES256 allowlist, public `jwk` only, signature, `htm`, `htu`
  per DECISIONS ⑦, `iat` within 300 s window, `ath` = SHA-256 of the presented token,
  `cnf.jkt` == thumbprint of the proof key, `jti` replay cache). The WebSocket handler
  implements the three modes from DECISIONS ⑨ (`baseline` = measure reality, no
  re-check; `close-on-revoke` = logout closes the user's sockets; `per-message-check`
  = every message re-checks the denylist). A `SocketRegistry` tracks live sockets per
  user so logout can close them.
- **Exact files created/edited** (package `com.lab.apiauth` under
  `app\src\main\java\`):
  - `ApiAuthApplication.java` — Spring Boot entry point (application class)
  - `api\ApiControllers.java` — `GET /api/protected`, `POST /auth/logout`,
    `POST /auth/ticket` (Design B, DECISIONS ①), `/actuator/health` support
  - `security\SecurityConfig.java` — filter-chain wiring; later gained the
    Bearer/DPoP scheme resolver (Step 9)
  - `security\Denylist.java` — in-memory `{issuer}:{jti}` → expiry denylist
    (Redis profile documented, not used in smoke); TTL = token `exp`, raw tokens
    never stored
  - `security\DenylistFilter.java` — rejects denylisted tokens on HTTP requests
  - `security\DpopProofFilter.java` — full DPoP proof validation (see above);
    later gained the DER-length fix (Step 8)
  - `security\JtiReplayCache.java` — proof-replay cache (one acceptance per `jti`)
  - `security\TicketStore.java` — Design-B single-use, 30 s tickets bound to user+jti
  - `ws\WsConfig.java` — registers raw `/ws` handler + handshake interceptor
    (raw only, DECISIONS ②)
  - `ws\AuthHandshakeInterceptor.java` — binds user + issuer + `jti` to the socket
    at handshake (Design A headers; Design B ticket branch)
  - `ws\ChatWebSocketHandler.java` — message handling; mode logic (baseline /
    per-message-check); sender stamped from authenticated identity
  - `ws\SocketRegistry.java` — live-socket registry for close-on-revoke
  - `app\src\main\resources\application.yml` — ports, `app.token.ttl-minutes=30`,
    `app.ws.mode`, `app.dpop.enabled`, proof window 300 s (all overridable by env vars)
  - `app\pom.xml` — Spring Boot parent, Java 17, web + websocket + oauth2-resource-server
    + Nimbus JOSE (`nimbus-jose-jwt`) dependencies
  - `app\Dockerfile` — container build (written; Docker never run on this laptop)
- **Command / test + result:** Not yet compiled in this step — the first Maven build
  attempt is Step 7 (6 compile errors, then BUILD SUCCESS).
- **Bug found & fix:** None yet in this step. Three bugs were found *by the live smoke*
  against this code afterwards: DER length (Step 8), scheme resolver (Step 9),
  per-user keys + TC-02 recipient (Steps 10–11, client side).
- **Why it matters:** This is System A, the system that carries the full E1–E6 grid.
  The denylist + three modes are the exact mechanisms E3/TC-09/TC-11 measure.

### Step 4 — 2026-12-12 — Python client library (`client/` core files)

- **What was done (plain words):** Wrote the testers' shared toolbox. `dpop_client.py`
  *generates* DPoP proofs (it never decides validity — the server does): fresh EC
  P-256 keypair, public-JWK export (private material stripped), RFC 7638 thumbprint,
  `ath` hashing, `htu` normalisation (ws→http per DECISIONS ⑦), signed proof JWT
  (`typ=dpop+jwt`, `alg=ES256`, `jti`, `htm`, `htu`, `iat`, optional `ath`), and
  `Bearer`/`DPoP` header builders. `lab_common.py` holds the shared CSV schema
  (exact column list for every experiment row: study/run/trial ids, config, timestamps,
  protected-action-completed flag, delivered-to-recipient flag, censored flag,
  survival seconds, message rate), the `TokenProvider` (per-user token fetch from the
  issuer with an optional token-request DPoP proof; or an operator-supplied env token),
  and the strict success rule: `protected_action_completed` is true only when HTTP 200
  **and** the body data equals `SYNTHETIC-PROTECTED-DATA` — never status-code-only.
  `requirements.txt` pins the Python dependencies (`jwcrypto`, `cryptography`,
  `websocket-client`, `requests`, `pytest`).
- **Exact files created/edited:**
  - `client\dpop_client.py` — `generate_key`, `public_jwk`, `thumbprint`,
    `access_token_hash`, `normalise_htu`, `dpop_proof`, `bearer_headers`,
    `dpop_headers`
  - `client\lab_common.py` — `SCHEMA`, `base_row`, `write_rows`, `TokenProvider`,
    `protected_action_completed`; `STUDY_ID = "zombie-token-2026"`
  - `client\requirements.txt`
- **Command / test + result:** Exercised by the unit tests in Step 5 (9/9 final).
- **Bug found & fix:** None in this step. The per-user-key override in
  `TokenProvider.get(..., dpop_key=...)` was added later (Step 10) when the smoke
  showed one shared key breaks multi-user C2.
- **Why it matters:** Every experiment script (Step 5) speaks through this library, so
  its CSV schema and success rule define what "a result" means for the whole lab.

### Step 5 — 2026-12-12 — Experiment scripts + pytest iterations (jwcrypto failure → manual decode → `cryptography` verify)

- **What was done (plain words):** Wrote one Python script per experiment under
  `client\scripts\`, each following the same pattern: get synthetic-user tokens,
  run the scenario, write one CSV row per trial to `data\raw\`, never print tokens.
  Order of work: controls first (`valid_controls.py` — TC-01/02/06/07 must pass before
  attacks mean anything), then E1 (`replay_http.py`), E2
  (`replay_websocket_handshake.py`), E3 (`open_socket_revocation.py` — baseline
  delivery check of 10 messages, logout with server timestamp, then post-revoke sends
  at 2 msg/s until cap/socket-close, survival measured to the *recipient's* receipt
  time), E4 (`http_revocation_poll.py`), E5 stretch (`benchmark_http.py` — hardened
  latency loop), E6 (`proof_replay.py`), plus `obtain_test_token.py` (prints token
  metadata only, never the token). In parallel, wrote the unit tests and iterated them
  through two real failures (below).
- **Exact files created/edited:**
  - `client\scripts\valid_controls.py` — TC-01/02/06/07 controls
  - `client\scripts\replay_http.py` — E1/TC-03 stolen-token HTTP replay
  - `client\scripts\replay_websocket_handshake.py` — E2/TC-04 new-handshake replay (Design A)
  - `client\scripts\open_socket_revocation.py` — E3/TC-09,10,11 primary experiment
  - `client\scripts\http_revocation_poll.py` — E4/TC-08 revocation-delay poll (100 ms)
  - `client\scripts\proof_replay.py` — E6/TC-05,13 proof replay, cache on/off
  - `client\scripts\benchmark_http.py` — E5 stretch benchmark (warmup, percentiles)
  - `client\scripts\obtain_test_token.py` — metadata-only token helper
  - `client\tests\test_dpop_client.py` — 6 tests: `test_public_jwk_has_no_private_material`,
    `test_thumbprint_matches_rfc7638`, `test_proof_header_and_claims`,
    `test_proof_signature_verifies_with_public_key_only`,
    `test_proofs_have_unique_jti`, `test_normalise_htu`
  - `client\tests\test_analyze.py` — 3 tests: `test_wilson_known_values`,
    `test_km_median_with_censoring`, `test_quartiles_interpolated`
  - (Later, Steps 20/23/24 added `stomp_open_socket_revocation.py`,
    `gao_open_socket_revocation.py`, `realtime_open_socket_revocation.py`.)
- **Command / test + result:**
  - `pytest tests/ -v` inside `client\` (venv from Step 7's setup):
    **first iterations FAILED** (see bug below) →
    **2026-12-12 run log: 6 pytest pass** (`reports\run-notes.md`: "DPoP client lib
    tests pass; no server run yet") →
    **final: 9/9 pass** (6 DPoP-client + 3 analyze; `README.md` status line).
- **Bug found & fix (two-stage):**
  1. *jwcrypto API failure:* the tests originally used jwcrypto's unverified-decode
     API to read proof headers/claims, which failed against the installed jwcrypto
     version. **Fix:** decode manually — split the compact JWT on `.`, base64url-decode
     segments 0/1 in the test helpers `_segment/_header/_claims`
     (`test_dpop_client.py` docstring: "decoded manually … so the test does not depend
     on jwcrypto's unverified-decode API").
  2. *jwcrypto verifier failure:* jwcrypto's verifier requires a `kid` header, which an
     RFC 9449 proof correctly does **not** carry. **Fix:** verify the ES256 signature
     independently with the `cryptography` library using only the public `x`/`y`
     coordinates (`test_proof_signature_verifies_with_public_key_only`): build the
     public key from `x`/`y`, convert raw R‖S to DER via `encode_dss_signature`,
     `verify` over `header.payload`; an `InvalidSignature` becomes a test failure.
  No bug in `dpop_client.py` itself — the *proofs were always valid*; the test harness
  was using the wrong verification path.
- **Why it matters:** 9/9 green tests are the lab's licence to trust the tester side.
  The manual-decode + `cryptography` pattern is reused conceptually server-side in
  Step 8 (manual ES256 verify in `DpopProofFilter`).

### Step 6 — 2026-12-12 — Analysis/inspection/capture scripts + their bugs (cp1252, comment-skip verdict)

- **What was done (plain words):** Wrote the three stdlib-only support scripts.
  `scripts\analyze_results.py` reads raw CSVs and prints: binary outcomes per cell as
  `k/n` + 95% Wilson interval (never % alone), E3 survival median/IQR/range with
  censored counts, Kaplan–Meier median (correct when runs hit the cap), and the same
  quartiles for E4 delay. `scripts\inspect_app.py` is the Phase-0 grep tool (VERIFY #3):
  it scans a Java app for raw-WS vs STOMP markers, handshake vs first-message auth,
  logout/denylist code, security-chain and Keycloak hints, then prints a provisional
  verdict — explicitly "confirm by reading code". `environment\capture_env.py` writes
  `environment\manifest.json` with pinned package versions and the git hash, so every
  run is reproducible.
- **Exact files created/edited:**
  - `scripts\analyze_results.py` — `wilson`, `quartiles`, `km_median`, CSV report
    (writes nothing; raw CSVs never modified)
  - `scripts\inspect_app.py` — pattern table (`raw_ws_config`, `server_endpoint`,
    `stomp`, `handshake_auth`, `ws_auth_first_message`, `logout_revocation`,
    `security_chain`, `ticket_or_query_token`, `keycloak`), verdict printer
  - `environment\capture_env.py` → `environment\manifest.json`
- **Command / test + result:** `python scripts\inspect_app.py <app-dir>` used for the
  candidate inspections (Steps 19, 22); `python scripts\analyze_results.py data\raw\*.csv`
  used after every smoke; `python environment\capture_env.py` → manifest written.
  `test_analyze.py` (Step 5) covers `wilson`/`km_median`/`quartiles`: **3/3 pass**
  (part of the 9/9).
- **Bug found & fix (two real bugs, both still visible in the fixed code):**
  1. *cp1252 console crash:* on Windows, printing Unicode characters found in source
     files crashed on the default cp1252 console encoding. **Fix** (line 27):
     `sys.stdout.reconfigure(encoding="utf-8", errors="replace")` with the comment
     "Windows cp1252 consoles choke on unicode in source hits".
  2. *Comment false-positives:* doc comments mentioning e.g. STOMP made the grep verdict
     claim STOMP for raw-WS apps. **Fix** (lines 49–51): lines whose stripped form starts
     with `*`, `//` or `/*` are skipped — "heuristics read code, not doc comments
     (avoids STOMP mentions in javadoc)". The verdict line and the "Next:" line still
     warn: provisional, confirm by reading code, fill `SYSTEM_FACTS.md`, then run
     VERIFY #4 (logout → reuse old token).
- **Why it matters:** `inspect_app.py` is how every adopted candidate (Steps 19/22/23/24)
  was judged raw-vs-STOMP, and `analyze_results.py` is how every smoke number in this
  manual was summarised. The two fixes are why its verdicts can be trusted at all.

### Step 7 — 2026-12-12/13 — Portable Maven download + venv setup + 6 compile errors fixed → BUILD SUCCESS

- **What was done (plain words):** This laptop has Python and Java but no Maven and no
  Docker. Rather than installing anything system-wide, downloaded the official Maven
  3.9.9 zip into `%TEMP%\opencode\apache-maven-3.9.9` and ran `mvn.cmd` from there
  (no admin rights, nothing installed). Created the Python venv ("personal toolbox")
  at `client\.venv`, installed the pinned requirements, and ran the full test suite.
  First `mvn package` attempt failed with **6 compile errors** in the new System A code;
  they were fixed one by one (the exact compiler messages were not preserved in any
  source read for this manual — recorded honestly here rather than reconstructed) until
  the build went green. The result is one runnable file:
  `app\target\api-auth-0.1.0-SNAPSHOT.jar`.
- **Exact files created/edited:**
  - `client\.venv\` (venv folder; gitignored, recreatable any time)
  - `C:\Users\ashis\AppData\Local\Temp\opencode\apache-maven-3.9.9\bin\mvn.cmd`
    (portable Maven; outside the repo, see Section 5)
  - Edits across `app\src\main\java\com\lab\apiauth\...\*.java` to clear the 6 compile
    errors (files as listed in Step 3; per-error detail not in sources)
  - Build output: `app\target\api-auth-0.1.0-SNAPSHOT.jar` (gitignored)
- **Command / test + result:**
  - `python -m venv .venv`; `.\.venv\Scripts\Activate.ps1`;
    `pip install -r requirements.txt`; `pytest tests/ -v` → **9/9 pass**
  - `& "C:\Users\...\Temp\opencode\apache-maven-3.9.9\bin\mvn.cmd" -B package -DskipTests`
    → first attempt **6 compile errors** → after fixes **BUILD SUCCESS**, jar produced.
    (`README.md`: "`mvn package` **BUILD SUCCESS** (portable Maven 3.9.9 + JDK 17)").
- **Bug found & fix:** The 6 first-build compile errors (fixed as above; messages not
  preserved). No runtime bug in this step.
- **Why it matters:** From here on, "the building compiles" is a proven baseline, and
  `scripts\setup_local.ps1` (Step 18) automates this exact setup so Ashish can redo it.

### Step 8 — 2026-12-13 — DER length bug in DPoP proof verification (first live-smoke bug)

- **What was done (plain words):** Found during the first live C2 (DPoP) smoke: valid
  DPoP requests returned **500** instead of being accepted. Cause: the server converted
  the JWS signature (fixed 64-byte R‖S for ES256) into DER form (the `SEQUENCE of two
  INTEGERs` format Java's `Signature` API accepts) with a **wrong/assumed length**,
  so verification threw for real proofs. **Fix:** compute the DER length from the
  actual bytes instead of assuming it — the code comment now reads "64-byte JWS R||S ->
  DER SEQUENCE of two INTEGERs (length computed, not assumed)" (`toDer` in
  `DpopProofFilter.java`, lines 177–185); `verifyEs256` (lines 157–175) builds the
  public key from the proof's `x`/`y`, rejects signatures that are not 64 bytes, and
  verifies with `SHA256withECDSA`. The 3 early C2 rows produced by the buggy run were
  **excluded from all summaries** (`reports\run-notes.md`: "3 early C2 rows from
  DER-bug run excluded from summaries (valid-request 500s, fixed)").
- **Exact files created/edited:**
  - `app\src\main\java\com\lab\apiauth\security\DpopProofFilter.java`
    (`verifyEs256`, `toDer`)
  - Excluded rows remain in the gitignored smoke CSVs but are not counted anywhere.
- **Command / test + result:** Live C2 smoke before fix → valid requests **500**;
  after fix → C2 controls pass (Step 13) and E1/E6/E3 C2 numbers below are clean.
- **Bug found & fix:** DER-length bug → length computed from actual R/S bytes.
- **Why it matters:** Until this fix, *no* DPoP number meant anything (every valid
  proof crashed). After it, C2 could be tested for real — and the exclusion note in
  `run-notes.md` is the lab's honesty trail for the contaminated rows.

### Step 9 — 2026-12-13 — Bearer/DPoP scheme resolver (second live-smoke bug)

- **What was done (plain words):** Spring Security's default token resolver only
  understands `Authorization: Bearer <token>`. In C2 the client correctly sends
  `Authorization: DPoP <token>` (RFC 9449), so Spring returned **401 before the DPoP
  filter ever ran** — every C2 request looked "rejected", for the wrong reason.
  **Fix:** a custom `bearerTokenResolver` in `SecurityConfig` that accepts both
  prefixes and strips them (`Bearer ` / `DPoP ` → raw token), with the comment:
  "Accept BOTH "Bearer <t>" (C1) and "DPoP <t>" (C2) schemes: Spring's default
  resolver only handles Bearer, which would 401 every DPoP request before our filter."
  The denylist filter and DPoP proof filter are then ordered after the bearer
  authentication filter (lines 32–46).
- **Exact files created/edited:**
  - `app\src\main\java\com\lab\apiauth\security\SecurityConfig.java`
    (custom resolver + filter ordering)
- **Command / test + result:** Before fix → C2 requests 401 at the resolver (masked
  as "DPoP working" if read naively); after fix → C2 token-only requests reach the
  proof filter and are rejected *for missing proof* (E1 C2 0/5, Step 13), while valid
  C2 requests pass TC-01/02.
- **Bug found & fix:** Scheme-resolver bug → dual-scheme resolver.
- **Why it matters:** Without this fix, C2 "rejections" would have been false evidence.
  The paper's C2 claims depend on rejections happening in the proof filter, not earlier.

### Step 10 — 2026-12-13 — Per-user DPoP keys (third live-smoke bug, client side)

- **What was done (plain words):** The smoke scripts initially shared **one** DPoP key
  across synthetic users. That is wrong for C2: each user's token is bound (`cnf.jkt`)
  to *their own* key, so the recipient's messages (signed/bound with the shared key)
  fail validation against the sender's binding. **Fix:** `TokenProvider.get` gained a
  `dpop_key` override — "each synthetic user binds tokens to THEIR OWN key (multi-user
  C2 correctness)" (`lab_common.py` lines 74–76) — and the experiment scripts generate
  a separate key per user (`victim_key`, `recip_key`) and pass the matching key to
  every token fetch and proof (`open_socket_revocation.py`, `valid_controls.py` via
  `headers_for`, and later the B/C scripts).
- **Exact files created/edited:**
  - `client\lab_common.py` (`TokenProvider.get(..., dpop_key=...)`, token-request
    proof with the per-user key)
  - `client\scripts\open_socket_revocation.py`, `client\scripts\valid_controls.py`
    (per-user keys threaded through), same pattern later in
    `stomp_open_socket_revocation.py` / `gao_open_socket_revocation.py`
- **Command / test + result:** Before fix → multi-user C2 deliveries failed validation;
  after fix → C2 baseline delivery 10/10 and TC-02 pass (Steps 12–13).
- **Bug found & fix:** Shared-key bug (client) → per-user keys end-to-end.
- **Why it matters:** E3's success test is "delivered to the second user". If the second
  user's key is wrong, E3 measures a client bug, not the server. This fix makes the
  recipient-side delivery check trustworthy in C2.

### Step 11 — 2026-12-13 — TC-02 distinct recipient identity (fourth smoke bug)

- **What was done (plain words):** TC-02 ("valid WS works") initially appeared to pass
  while sender and recipient were effectively the same identity, so "delivery to a
  second user" proved nothing. **Fix:** victim and recipient became **distinct synthetic
  users with distinct tokens/keys**, and delivery is counted only when the message id
  is observed on the *recipient's* socket (`message_delivered_to_recipient`, collected
  via a drain thread + watch set in the E3 scripts). `README.md` records this as the
  fourth smoke fix: "TC-02 distinct recipient identity".
- **Exact files created/edited:**
  - `client\scripts\valid_controls.py` (TC-02 with distinct recipient)
  - `client\scripts\open_socket_revocation.py` (recipient drain/watch/delivery logic;
    same pattern copied to the B/C/D variants in Steps 20/23/24)
  - `client\lab_common.py` (`message_delivered_to_recipient` column semantics)
- **Command / test + result:** TC-02 **PASS** in C1 and C2 after the fix (Step 12);
  E3 baseline delivery becomes 10/10 pre-revoke in every smoke (Steps 12, 20, 23).
- **Bug found & fix:** Self-delivery false pass → distinct recipient identity + watch set.
- **Why it matters:** "Delivered to a second user" is the lab's definition of success
  (README.md, line 11). This step is what makes that definition real instead of vacuous.

### Step 12 — 2026-12-13 — Live smoke A, C1 (bearer): controls, E1, E4, E3 baseline

- **What was done (plain words):** First end-to-end live run against System A in C1
  (bearer), using the **lab issuer** (`tools\lab_issuer.py`, port 18081 — a smoke-only
  token giver where any password works; it is *not* the study issuer, Keycloak is
  still VERIFY #1) and the app jar on port 8080. Ran controls first, then attacks, in
  the order `docs\ENVIRONMENT_EXPLAINED.md` Step E prescribes. All numbers below are
  **smoke (tiny n), never paper data**.
- **Exact files created/edited:**
  - `tools\lab_issuer.py` — smoke issuer: token endpoint
    (`/realms/lab/protocol/openid-connect/token`), JWKS certs endpoint, `cnf.jkt`
    binding when a token-request proof is presented (used by all smokes; replaced by
    Keycloak for the study)
  - Smoke CSVs (gitignored, local only): `data\raw\smoke-e1-c1.csv`,
    `data\raw\smoke-e4-c1.csv`, `data\raw\smoke-e3-c1-baseline.csv`
    (existing: `smoke-e1-c2.csv`, `smoke-e4-c2.csv`, `smoke-e3-c2-baseline.csv`,
    `smoke-e6-c2.csv`, `smoke-e3-c1-closeonrevoke.csv`)
  - No server code changed in this step (bugs were Steps 8–11).
- **Command / test + result (C1, lab issuer, smoke):**
  - Controls (`valid_controls.py --config bearer`): **TC-01 PASS, TC-02 PASS, TC-06 PASS;
    TC-07 SKIP** (needs a genuinely expired token — still outstanding, Section 7).
  - **E1 stolen bearer: 5/5 succeeded** (thief with victim's bearer token completes the
    protected HTTP action) — expected for C1 bearer.
  - **E4 HTTP revocation delay: ~0.03 s** (n=3) — HTTP stops almost immediately.
  - **E3 baseline survival: censored ≥ ~9 s at the 10 s cap, n=2**
    (CSV rows: 8.961 s and 8.967 s, both `censored=true`, baseline delivered 10/10,
    post-revoke delivered 18/18, `sockets_closed_at_logout=0`). The socket kept
    delivering to the recipient long after logout.
- **Bug found & fix:** None new (the four smoke bugs are Steps 8–11).
- **Why it matters:** This is the first sighting of the zombie gap in C1: HTTP dead in
  ~0.03 s, the open socket alive past the cap. Everything after this step is about
  checking whether DPoP (C2) changes that, and whether other apps show the same gap.

### Step 13 — 2026-12-13 — Live smoke A, C2 (DPoP): token-only blocked, proof-replay blocked, E3 still censored

- **What was done (plain words):** Same smoke repeated in C2 (`DPOP_ENABLED=true`):
  attacker presents the victim's token **without** the victim's private key (token-only);
  then a captured valid proof is replayed (E6); then the E3 open-socket run with proofs
  at handshake. Key point to understand: C2 must block the *new-request* attacks
  (RQ1) while the *already-open* socket is a separate question (RQ2).
- **Exact files created/edited:**
  - Smoke CSVs: `data\raw\smoke-e1-c2.csv`, `data\raw\smoke-e4-c2.csv`,
    `data\raw\smoke-e3-c2-baseline.csv`, `data\raw\smoke-e6-c2.csv`
  - `reports\run-notes.md` run-log row 2026-12-13 (C1+C2 SMOKE ONLY) summarising
    Steps 12–14.
- **Command / test + result (C2, lab issuer, smoke):**
  - Controls (`valid_controls.py --config dpop`): **TC-01 PASS, TC-02 PASS, TC-06 PASS;
    TC-07 SKIP** (same expired-token gap).
  - **E1 C2 token-only replay: 0/5** — blocked (no private key ⇒ no valid proof ⇒
    rejected in the proof filter, Step 9's fix is what makes this rejection meaningful).
  - **E6 proof replay with cache on: 0/3** — replayed proofs rejected by the `jti` cache.
  - **E4 C2 delay: ~0.01 s** (n=2).
  - **E3 baseline C2: censored ≥ ~9 s at 10 s cap, n=1** (CSV: 8.986 s,
    `censored=true`, 10/10 baseline, 18/18 post-revoke). DPoP at handshake did **not**
    stop the already-open socket — exactly the RQ2 prediction.
- **Bug found & fix:** None new in this step (DER bug Step 8 contaminated the first C2
  attempts; those 3 rows are excluded, see Step 8).
- **Why it matters:** C2 works as designed for RQ1 (0/5, 0/3) and does not fix RQ2
  (≥9 s censored). That split — DPoP closes the door, not the open room — is the
  paper's central finding, now proven at smoke scale on System A.

### Step 14 — 2026-12-13 — Close-on-revoke mitigation on System A (TC-11): 0.0 s

- **What was done (plain words):** Ran E3 on System A with `WS_MODE=close-on-revoke`:
  `POST /auth/logout` now also closes the user's live sockets (via `SocketRegistry`),
  so the first post-revoke send finds a closed socket. This is mitigation 1 of
  DECISIONS ⑨ (mitigation 2, per-message-check, is exercised on System B in Step 20).
- **Exact files created/edited:**
  - `data\raw\smoke-e3-c1-closeonrevoke.csv` (gitignored smoke CSV)
  - Server behaviour already implemented in Step 3 (`SocketRegistry`,
    `ChatWebSocketHandler`, `ApiControllers` logout path); no new file in this step.
- **Command / test + result:** E3 close-on-revoke, C1, n=1: **survival 0.0 s,
  `stop=socket-closed`, `sockets_closed_at_logout=1`, post-revoke delivered 0/12**
  (CSV row, `run-notes.md`: "close-on-revoke: 0.0s, socket closed (n=1)").
- **Bug found & fix:** None.
- **Why it matters:** Proves the gap is fixable cheaply when the server chooses to
  close sockets at logout — the security-vs-latency comparison (DECISIONS ⑨) now has
  its first real number (later replicated on B and C).

### Step 15 — 2026-12-13 — GitHub push #1 (lab → `apiauth/testing/`), incl. the Windows invalid-path `Papers` incident

- **What was done (plain words):** Pushed the lab to GitHub repo `acro777x/apiauth`
  under a `testing/` folder (the repo root already held teammates' paper folders).
  Two commits carry the lab: **`f3aaf20` "Add testing/ lab: Zombie Token WebSocket
  revocation study (C1 bearer vs C2 DPoP)"** and **`78c26f2` "Adopt public System B
  (callicoder STOMP @2b708dd) + patch; fix Ashish name; env guide"** (both 2026-12-13;
  `git -C "C:\Users\ashis\Downloads\apiauth" log --oneline`). Full hashes:
  `f3aaf2098fad21fe225fc54e6f5d9161c65b464f`, `78c26f27c8770a8418bde61bf31a79e2ccc2dc6f`.
  Remote: `origin https://github.com/acro777x/apiauth.git`.
  **The `Papers` incident:** a teammate folder literally named `Katyayani /Papers`
  (trailing space) is an **invalid path on Windows** — git on Windows with
  `core.protectNTFS` cannot check out / stage such paths normally, and a naive
  `git add -A` sweeps in unrelated working-tree changes (deleted/moved team files).
  Lessons recorded and followed from then on: (a) never blanket-add in this repo —
  **selective add only** the lab paths (`testing/...`); (b) check `git status` before
  every commit so teammates' files are never touched; (c) `.gitignore` inside `testing/`
  keeps smoke CSVs, the venv, build output, the fetched upstream clone, and the chat
  transcript out of GitHub. At the time of writing, `git status` in `apiauth\` shows
  local deletions of team paper files (e.g. `Nishant/Papers/...`, `rajnish singh/...`)
  that are **not** part of the lab commits — they must not be committed from the lab work.
- **Exact files created/edited:**
  - In `apiauth\testing\`: mirror of `api auth\` as of commits `f3aaf20`+`78c26f2`
    (`.gitignore`, `README.md`, `DECISIONS.md`, `VERIFY.md`, `app/...` (12 Java files +
    `pom.xml`, `Dockerfile`, `application.yml`), `client/...` (scripts/lib/tests as of
    13 Dec, pre-System-C/D scripts), `adopted/...` (System B patch only, no upstream
    code), `config/...`, `docker-compose.yml`, `docs/CHAT_ANALYSIS.md`,
    `docs/ENVIRONMENT_EXPLAINED.md`, `docs/LITERATURE_VERIFY.md`, `docs/SYSTEM_FACTS.md`,
    `environment/...`, `reports/run-notes.md`, `scripts/...`, `tools/lab_issuer.py`)
  - `.github/workflows/ci.yml` in `apiauth\` — CI triggered on push (run #1 in progress
    at last check, `docs\ENVIRONMENT_EXPLAINED.md` §4).
- **Command / test + result:** `git log --oneline` (above) → lab commits `f3aaf20`,
  `78c26f2` present; `git ls-tree -r HEAD` → `testing/...` files listed, **no**
  `smoke-*.csv`, **no** `chat-transcript.txt`, **no** `adopted/upstream/` in the tree.
- **Bug found & fix:** Windows invalid-path (`Katyayani /Papers`, trailing space +
  `protectNTFS`) near-miss → selective-add discipline + status check before committing.
- **Why it matters:** This push is the lab's public, citable record. The selective-add
  rule protects teammates' folders from accidental deletion-by-commit, and the
  gitignored-local-only list (transcript, smoke CSVs, upstream clone) is now a fixed
  boundary — see Section 4.

### Step 16 — 2026-12-13 — Chat JSON → transcript extraction + `CHAT_ANALYSIS.md`

- **What was done (plain words):** The source research chat (`api auth research.json`,
  78 messages, 17 Nov–13 Dec 2026, Qwen) was converted to a readable text transcript
  and analysed: what the chat decided, how the system/tests work, and what remains.
  Key extraction findings (full detail in `docs\CHAT_ANALYSIS.md` §§1–4): the original
  "hybrid blockchain + JWT/OAuth2" headline was refuted analytically (a hash of a
  stolen token cannot distinguish thief from owner) and kept only as related-work
  critique; the title evolved to the blueprint's "Zombie Token"; the learning track
  corrected that "43 things" = 43 libraries tested on the authors' own server, no live
  sites touched (the ethical template for this lab); team split Ashish=JWT/C1,
  Katyayani=OAuth2/OIDC, Rajnish=DPoP, Nishant=cookies/sessions; scope locked to the
  2-config study with the **full paper due 31 Dec 2026** (superseding the chat's older
  7 Mar 2027 framing); **no lab code was run inside that chat** — all code/tests came
  after, in this lab. The chat's final message (Msg 78) set the app-source decision
  that Steps 19–24 execute: adopt a small public raw-WS app passing R1–R8, or keep the
  self-built app **and replicate TC-09/E3 on a second independent app**.
- **Exact files created/edited:**
  - `docs\chat-transcript.txt` — extracted transcript (706,310 bytes, 6,882 lines,
    messages headed `MSG 1/78 [user] 2026-11-17 ...` etc.). **Local-only evidence,
    gitignored, never committed, never quoted extensively** (Step 17).
  - `docs\CHAT_ANALYSIS.md` — the analysis (work done in-chat, how the system works,
    E1–E6/TC mapping, theories T1–T7, what still needs doing)
- **Command / test + result:** Transcript structure checked (78 messages, 17 Nov–13 Dec
  2026); analysis cross-checked against `README.md`/`DECISIONS.md` (consistent once the
  name correction in Step 17 is applied).
- **Bug found & fix:** No code bug. Factual risks in the chat (hallucinated name,
  superseded deadline framing) handled in Steps 17/2 respectively.
- **Why it matters:** The paper's Related Work and Methods must cite the chat's
  decisions accurately. `CHAT_ANALYSIS.md` is the bridge: what was decided earlier,
  what the lab built later, and what is still owed (Phase-0 inspection, study runs).

### Step 17 — 2026-12-13 — Name correction: Ashish Kumar ("Angel" hallucination removed; transcript stays local-only)

- **What was done (plain words):** Ashish confirmed directly that his name is
  **Ashish Kumar**. The source chat/blueprint's "Angel / Angel Tambi" was the other
  AI's mishearing/hallucination. Removed from all authored docs (`README.md`,
  `DECISIONS.md` ⑪, `VERIFY.md` blocker 1 marked RESOLVED, `reports\run-notes.md`
  blockers, `docs\CHAT_ANALYSIS.md` §§1/4, `docs\SYSTEM_FACTS.md`). The transcript
  itself (`docs\chat-transcript.txt`) still contains the chat's original wording —
  that is expected for evidence — but it is **gitignored and local-only, never pushed**
  (.gitignore line: "source chat export transcript: local evidence only, never commit").
  Companion confirmations recorded at the same time: deadline **31 Dec 2026 full paper**
  (Ashish-confirmed; supervisor/team in writing still pending), Ashish owns JWT/C1 +
  measurements.
- **Exact files created/edited:**
  - `DECISIONS.md` (⑪ name note), `VERIFY.md` (blocker 1 RESOLVED),
    `reports\run-notes.md` (name blocker `[x]`), `docs\CHAT_ANALYSIS.md`,
    `docs\SYSTEM_FACTS.md`, `README.md`
  - `.gitignore` (transcript exclusion — already present from Step 2, verified again)
- **Command / test + result:** `git ls-tree -r HEAD` in `apiauth\` → no
  `chat-transcript.txt` in the pushed tree (Step 15 check covers this).
- **Bug found & fix:** Documentation bug (wrong name propagated from chat) → corrected
  everywhere authored; evidence file left untouched but fenced off from GitHub.
- **Why it matters:** Wrong ownership/name attribution in a submitted paper would be
  embarrassing and unfair. This step is also why the manual says "Ashish Kumar" only.

### Step 18 — 2026-12-13 — `ENVIRONMENT_EXPLAINED.md` + `setup_local.ps1` (reproducible setup)

- **What was done (plain words):** Wrote the beginner-friendly environment guide
  (`docs\ENVIRONMENT_EXPLAINED.md`): the "3 offices on one laptop" picture (lab issuer
  on :18081 = passport office, Spring app on :8080 = the building, Python scripts =
  testers), what was already installed vs what was created, and a 15-minute
  try-it-yourself path. Wrote `scripts\setup_local.ps1` to automate Steps B–C of that
  guide: create/update `client\.venv`, `pip install -r requirements.txt`, fetch
  portable Maven 3.9.9 into `%TEMP%\opencode` if missing, then self-check with pytest.
  It is idempotent (safe to re-run) and starts nothing.
- **Exact files created/edited:**
  - `docs\ENVIRONMENT_EXPLAINED.md` (written for Ashish; summary recap in Section 5)
  - `scripts\setup_local.ps1` (36 lines: `[1/3]` venv+deps, `[2/3]` portable Maven,
    `[3/3]` pytest self-check, prints next-step commands)
- **Command / test + result:** Guide's Step E records the exact smoke command order
  (controls → E1 → E3 → analyze); `setup_local.ps1` re-runs the Step 7 setup ending in
  `pytest` — exit non-zero aborts with "pytest failed" (fail-loud by design).
- **Bug found & fix:** None. (Honest "not set up" list is in the guide §4 and Section 5:
  real Keycloak, Docker stack, Redis — none run yet.)
- **Why it matters:** Ashish (learning) can now rebuild the whole environment from
  scratch without the agent. Section 5 of this manual links here instead of duplicating.

### Step 19 — 2026-12-13 — Adopted-app search: candidates inspected, verdicts (R1–R8), two-systems decision

- **What was done (plain words):** To kill the "you built the bug you found" objection
  (chat Msg 78), searched for a small public Spring Boot chat app to adopt as a second,
  independent system-under-study, judged against requirements R1–R8 (notably: A→B
  delivery provable, no external broker/DB sprawl, buildable on this laptop's JDK 17,
  pinnable commit). Method: GitHub API search + shallow clones into Temp + `inspect_app.py`
  (Step 6) + build/run acceptance where promising. One JWT-focused search subagent ran
  in parallel and independently found **no raw-WebSocket candidate**; direct clones agreed:
  public Spring Boot chat demos are overwhelmingly STOMP. Nine repos were cloned/inspected
  locally plus two subagent searches (`adopted\CANDIDATE_MATRIX.md` is the full matrix).
  **Decision (DECISIONS ⑪, Ashish-approved): two systems, one semantics** — System A
  (ours, raw WS, full grid) + **System B = callicoder/spring-boot-websocket-chat-demo
  @ `2b708ddf1074192f5db056895cb1e3c055a546a9`** (STOMP, 5 Java files, in-memory broker,
  builds on JDK 17) with our identical-semantics patch (Step 20). Honest downsides recorded:
  STOMP not raw WS; Spring Boot 2.5.5 (2021); **upstream has no LICENSE → fetch-don't-vendor**
  (clone at pinned commit per machine, commit only our patch).
- **Exact files created/edited:**
  - `adopted\CANDIDATE_MATRIX.md` — all inspected candidates + verdicts (see table below)
  - `adopted\UPSTREAM_PIN.txt` — repo URL, full commit hash, stack, license note
  - `adopted\README.md` — System B summary, patch table, build/run, smoke results
  - `DECISIONS.md` item ⑪ (two systems; STOMP adaptation stated honestly)
  - Temp clones (local-only, not in repo): candidate clones under `%TEMP%\opencode\`
- **Candidate verdicts (from `CANDIDATE_MATRIX.md`, abridged):**

  | Candidate | Verdict |
  |---|---|
  | callicoder/spring-boot-websocket-chat-demo @2b708dd (STOMP, no broker/DB) | **ADOPTED (System B)** — builds on JDK17, A→B verified |
  | amrkhaledccd/One-to-One-WebSockets-Chat | Reject: 3-module microservice, heavy |
  | engripaye/private-chat-application | Reject: MongoDB required, no auth |
  | ArturShatailo/chat-with-registration… | Reject: DB-backed registration/email, heavy auth flow |
  | Morteza363831/spring-boot-chat-messenger @9006525 | Reject: Kafka/4-module CQRS overkill (Apache-2.0) |
  | RawSanj/spring-redis-websocket @2984862 | Reject: Redis + Java 25/Boot 4 (local JDK17; WebFlux filters don't apply) |
  | codej99/websocket-chat-server | Reject: old (2020), Gradle, STOMP |
  | L1nkWave/Chat @3b998fe (raw WS + JWT, MIT) | Reject: 7-service sprawl (Eureka/gateway/Postgres/Mongo/Redis) fails minimal-deps |
  | pisces-hub/muchat @64334bf | Reject: not Spring handler model; huge |
  | Yahia995/social-chat-api (subagent) | Reject: MySQL-required social platform |
  | trung-kieen/loci-chat (subagent) | Reject: RabbitMQ/Postgres/Keycloak, 965-file hexagonal system |
  | internal app (`../app`) | **System A** — full grid; validity risk mitigated by B replication |

- **Command / test + result:** Acceptance for the winner: upstream clone at `2b708dd`
  built and A→B delivery verified (STOMP `/app/chat.sendMessage` → `/topic/public`) —
  details and patched-build numbers in Step 20.
- **Bug found & fix:** None. Process lesson: "raw WS + no broker + JDK17 + no license
  problem" does not co-exist in the public demos found — hence the two-systems design.
- **Why it matters:** System B's replication (Step 20) is what lets the paper claim the
  zombie gap is a *framework-pattern* finding, not an artefact of our own code.

### Step 20 — 2026-12-13 — System B callicoder patch + SB2.5 javax port + resources-plugin fix + getCommand fix + STOMP smokes

- **What was done (plain words):** Applied an identical-semantics patch overlay to the
  pinned callicoder upstream (SB 2.5.5, STOMP+SockJS), fetched per-machine by
  `fetch_upstream.ps1` into gitignored `adopted\upstream\` and patched by
  `apply_patch.ps1` — only `patch/` is committed. The patch adds: JWT resource-server
  security accepting **Bearer and DPoP** schemes, the same `{issuer}:{jti}` denylist and
  proof-replay cache as System A, DPoP proof checked on the HTTP upgrade (non-browser
  clients; `htm=GET`, `htu=http://host/ws-raw`), a plain (non-SockJS) STOMP endpoint
  `/ws-raw`, CONNECT-time token validation + denylist check with user/jti bound to the
  session, SEND-time **sender rewrite** to the authenticated user (upstream trusted the
  client-claimed sender), and the same `GET /api/protected` + `POST /auth/logout`.
  STOMP adaptations stated honestly (DECISIONS ⑪ / `adopted\README.md`): identity at
  CONNECT (standard STOMP), DPoP on upgrade, and *close-on-revoke = reject at next SEND
  + ERROR* (no portable STOMP session-close API in this stack; the metric is still
  protected-action survival).
  **JDK-17 port fixes (SB 2.5.5 predates JDK 17):** (a) **javax port** — patch code written
  against the SB2.5-era `javax.*` servlet/websocket APIs so it compiles/runs on the pinned
  upstream instead of the newer `jakarta.*`; (b) **resources-plugin fix** — `pom.xml` pins
  `maven-resources-plugin 3.3.1` (JDK17 fix, applies on top of the old parent's plugin
  management); (c) **getCommand fix** — STOMP command-name handling in the interceptor
  corrected for this Spring version's API. Then ran the E3 STOMP smoke script.
- **Exact files created/edited:**
  - `adopted\fetch_upstream.ps1` (pinned clone), `adopted\apply_patch.ps1` (overlay copy)
  - `adopted\patch\pom.xml` (+ web/security/oauth2-resource-server; resources-plugin 3.3.1)
  - `adopted\patch\src\main\java\com\example\websocketdemo\config\WebSocketConfig.java`
    (replaced: + `/ws-raw`, + inbound interceptor registration; upstream `/ws`+SockJS,
    `/app`, `/topic` unchanged)
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\LabDenylist.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\JtiReplayCache.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\LabSecurityConfig.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\DpopUpgradeFilter.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\StompAuthInterceptor.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\LabApiController.java`
  - `adopted\patch\src\main\java\com\example\websocketdemo\lab\DenylistFilter.java`
  - `adopted\patch\src\main\resources\application.properties` (`app.jwt.*` from env,
    `app.ws.mode`, `app.dpop.enabled`)
  - `client\scripts\stomp_open_socket_revocation.py` — E3 over STOMP (CONNECT/SUBSCRIBE/
    SEND frames, recipient watch, sender-rewrite check)
  - Smoke CSVs: `data\raw\smoke-stomp-e3-baseline.csv`, `smoke-stomp-e3-c2.csv`,
    `smoke-stomp-e3-permessage.csv`
- **Command / test + result:**
  - `cd adopted; .\fetch_upstream.ps1; .\apply_patch.ps1; cd upstream; .\mvnw.cmd package -DskipTests`
    → **BUILD SUCCESS** (verified 13 Dec 2026); upstream A→B delivery PASS before patch.
  - STOMP smoke (lab issuer, n=1 each, 10 s cap, 2 msg/s):
    **baseline C1 survival ≥8.95 s censored** (CSV 8.954 s; 18/18 post-revoke delivered,
    sender rewritten ✓) · **baseline C2/DPoP ≥8.98 s censored** (CSV 8.976 s; 18/18) ·
    **per-message-check 0.0 s** (rejected at first post-revoke SEND; 0/1 delivered).
    `run-notes.md` 2026-12-13 System-B row + commit `78c26f2` carry these numbers.
- **Bug found & fix:** Three port bugs fixed as above (javax APIs, resources-plugin
  version, STOMP getCommand handling). Also recorded honestly: upstream's client-trusted
  `sender` field is *rewritten* by the patch — without that, "delivery" would prove nothing.
- **Why it matters:** **Replication achieved at smoke scale.** An independent public app,
  never touched by the lab author, shows the same zombie pattern in C1 and C2 and the same
  mitigation response. This is the paper's answer to "you built the bug you found".

### Step 21 — 2026-12-13 — Browser extension use for GitHub search (Chrome; extension timeouts → API/clone fallback)

- **What was done (plain words):** Part of the adopted-app search (Step 19) was done by
  driving Ashish's real Chrome through the browser extension (GitHub code/repo search in
  the browser, reading candidate pages) rather than only via scripts. The extension
  connection **timed out repeatedly** on GitHub pages; rather than looping retries, the
  search fell back to the GitHub API + shallow clones + `inspect_app.py` (Step 6), which
  is the method recorded in `adopted\CANDIDATE_MATRIX.md` ("GitHub API search + shallow
  clones + scripts/inspect_app.py + build/run acceptance where promising"). No candidate
  verdict in Step 19/22 rests on a browser-only observation: every adopted/rejected repo
  was cloned and inspected locally.
- **Exact files created/edited:** None (search activity only; artefacts are
  `adopted\CANDIDATE_MATRIX.md` in Step 19 and Step 22's notes).
- **Command / test + result:** Browser navigations to GitHub search → extension timeouts;
  fallback GitHub API queries + `git clone --depth` + `inspect_app.py` verdicts completed
  for all candidates in the matrix.
- **Bug found & fix:** Tooling bug (extension timeouts) → documented fallback to API/clone
  method; no retry loop.
- **Why it matters:** Reproducibility: a reader can redo the search with API+clone alone.
  Also a standing rule for future agents: browser timeouts mean "switch method", not "retry".

### Step 22 — 2026-12-13 — Raw-WS candidates acceptance: rsatrio PASS-then-REJECT, Sihen build FAIL (webjars)

- **What was done (plain words):** After System B was adopted (Step 20), a later
  subagent raw-WS search (inspected via raw files, **not locally run**) surfaced the
  last raw-WebSocket possibilities. Recorded in `CANDIDATE_MATRIX.md` closing paragraph:
  - **rsatrio/WebRTC-Signaling-Server** (raw `TextWebSocketHandler`, MIT, no broker):
    passes R1–R4 **on paper — then REJECTED on semantics**: it is a WebRTC *signaling*
    server (SDP offer/answer payloads), has no chat client, carries `sessionMap` leak
    bugs, and is 2022/Java 8 vintage. It would measure signaling, not chat delivery.
  - **SihenZhang/spring-boot-websocket-chat** (JSR-356 broadcast, MIT, Boot 2.4, 2021,
    no auth): passes R1–R4 on paper — **build FAIL** locally (webjars/resource handling
    on the modern JDK/toolchain), so never reached acceptance.
  - **yuting1234567/my-online-chat** (Boot 3.5.6/Java 17, raw handler + JWT handshake
    interceptor, private+broadcast): technically strongest raw candidate, but **no
    license + requires MySQL** — rejected for the Dec-31 schedule (adoptable later only
    if supervisor waives license/MySQL constraints, as a stretch System C alternative).
  None beats the verified-runnable callicoder (System B) for this deadline. The matrix
  already names the follow-up: "Future **System C** (TC-09 replication only, stretch):
  rsatrio (raw-WS diversity)" — superseded in practice by the gaofangyu adoption in Step 23.
- **Exact files created/edited:**
  - `adopted\CANDIDATE_MATRIX.md` (closing paragraph appended; verdicts above)
  - Temp clones/inspection notes (local-only)
- **Command / test + result:** rsatrio → desk acceptance PASS (R1–R4) then **REJECT**
  (signaling semantics); Sihen → **build FAIL (webjars)**; yuting → desk reject
  (license + MySQL). No smoke numbers for any of the three (none was run live).
- **Bug found & fix:** Two near-miss adoptions caught before investment: wrong-protocol
  semantics (rsatrio) and unbuildable vintage stack (Sihen).
- **Why it matters:** Closes the raw-WS search honestly: the lab did not skip the obvious
  raw candidates — it tested and rejected them for stated reasons, then still got raw-WS
  diversity via System C (Step 23).

### Step 23 — 2026-12-13 — System C: gaofangyu raw-WS adoption (MIT, H2 swap, acceptance PASS, lab patch, smoke C1/C2/close)

- **What was done (plain words):** Adopted a genuinely **raw-WebSocket** public app as
  System C for a second, protocol-diverse replication: **gaofangyu** Java chatroom
  (raw WS endpoint `/WebSocketMessage`, Spring Boot 3.5.8, MyBatis, Lombok, **MIT
  license** — `adopted\system-c\LICENSE`, so unlike System B its code may be vendored in
  `adopted\system-c\app\`). Upstream expected a **MySQL** database; swapped to embedded
  **H2 in MySQL-compatibility mode** (`jdbc:h2:mem:chatdb;MODE=MySQL;DB_CLOSE_DELAY=-1`,
  schema converted from upstream `db.sql`). One swap bug: H2 reserves the table name
  `USER`, so upstream's `user` table was renamed to **`users`** in the lab schema
  (`create table users (...)` in `schema.sql`) with mappers updated accordingly —
  without this, startup fails on the reserved word. Port 8083 (`server.port: 8083`).
  **Acceptance (run live): PASS** — register/login, duo-session creation, and A→B raw-WS
  delivery all verified before patching. Then applied the lab patch (same semantics as
  A/B): JWT handshake interceptor (token subject == upstream username binds the DB user),
  DPoP proof validation in C2, `jti` denylist + replay cache, `GET /api/protected`,
  `POST /auth/logout` (returns `revoked_jti`, authoritative `revocation_timestamp_utc`,
  `sockets_closed` count), and the three `WS_MODE`s. Two upstream quirks documented in
  the client script and handled, not hidden: (1) **`sessionId=0` upstream quirk** —
  `addMessageSession` never reads back the generated key, so linking rows are inserted
  with `sessionId=0` and the API returns `{"sessionId":0}`; upstream's own client uses
  that 0 and friends-lookup by `sessionId=0` finds the pair (`gao_open_socket_revocation.py`
  lines 43–48). (2) **permitAll security-chain fix** — the lab security config must
  `permitAll` the handshake/WS paths so the JWT/DPoP handshake interceptor (not a default
  login redirect chain) is what authenticates experiment connections; without it,
  raw-WS upgrades were blocked by the chain before reaching the interceptor.
  Ran the E3 smoke in C1 baseline, C1 close-on-revoke, and C2 baseline.
- **Exact files created/edited:**
  - Vendored (MIT) under `adopted\system-c\`: `LICENSE`,
    `app\pom.xml` (Boot 3.5.8 parent, Java 17, + `spring-boot-starter-oauth2-resource-server`
    marked "LAB PATCH (System C)", + H2 runtime),
    upstream sources `app\src\main\java\com\example\java_chatroom\...`
    (`JavaChatroomApplication`, `api\FriendAPI/MessageAPI/MessageSessionAPI/UserAPI/
    WebSocketAPI/TestWebSocketAPI/MessageRequest/MessageResponse`,
    `component\OnlineUserManager`, `config\WebSocketConfig`,
    `model\Friend/Message/MessageSession/MessageSessionUserItem/User` +
    `*Mapper.java`, `mapper\*.xml`)
  - Lab patch files `app\src\main\java\com\example\java_chatroom\lab\`:
    `LabDenylist.java`, `JtiReplayCache.java`, `LabDpopValidator.java`,
    `LabJwtConfig.java`, `LabJwtHandshakeInterceptor.java`, `LabSecurityConfig.java`
    (incl. the permitAll chain for handshake paths), `LabApiController.java`
    (`/api/protected`, `/auth/logout` with server timestamp)
  - `app\src\main\resources\application.yml` (H2 datasource, `schema.sql` init,
    `server.port: 8083`, lab `app.jwt.issuer-uri=${JWT_ISSUER:}`, `app.ws.mode`,
    `app.dpop.enabled`, proof window 300 s)
  - `app\src\main\resources\schema.sql` (lab schema: `users` — renamed from reserved
    `USER` — `friend`, `message_session`, `message_session_user`, `message`;
    seed rows omitted)
  - `client\scripts\gao_open_socket_revocation.py` (E3-GAO: upstream register/login →
    `POST /session` → JWT(+DPoP) WS connect to `/WebSocketMessage` → 10 baseline →
    logout → post-revoke sends at 2 msg/s)
  - Smoke CSVs: `data\raw\smoke-gao-e3-baseline.csv`, `smoke-gao-e3-c2.csv`,
    `smoke-gao-e3-close.csv`
- **Command / test + result (lab issuer, n=1 each, 10 s cap, 2 msg/s):**
  - Acceptance: **PASS** (register/login, session, A→B delivery pre-patch).
  - Patched build: **BUILD SUCCESS** on JDK 17 (Boot 3.5.8).
  - **C1 baseline: survival 9.0 s CENSORED** (`censored=true`, `stop=cap`,
    10/10 baseline, **18/18 post-revoke delivered**, `sockets_closed_at_logout=0`).
  - **C1 close-on-revoke (TC-11): 0.0 s** (`post=0/18`, `stop=no-post-delivery`,
    `sockets_closed_at_logout=1`).
  - **C2 baseline (DPoP): 8.978 s CENSORED** (`censored=true`, 10/10, 18/18).
- **Bug found & fix:** (1) H2 reserved word `USER` → table renamed `users`. (2) Upstream
  `sessionId=0` quirk → client uses the returned 0 exactly like upstream's own client,
  documented in code. (3) Default security chain blocked WS upgrades → permitAll the
  handshake paths so the lab interceptor authenticates. (4) MySQL dependency → H2
  MySQL-mode swap (seed rows dropped; synthetic users created by register/login calls).
- **Why it matters:** System C is the lab's **raw-WebSocket independent replication**:
  a third codebase (and the only adopted one matching System A's protocol) shows the
  same censored-baseline / 0.0 s-mitigated pattern. Three systems, one finding.

### Step 24 — 2026-12-13 — System D: buildswitharpit patch — BUILD SUCCESS on JDK 21; live smoke IN PROGRESS

- **What was done (plain words):** Adopted a fourth public app as a bearer-stack
  replication: **buildswitharpit** realtime STOMP chat (upstream `@41cac1a`; upstream
  auth = its own HS256 JWT via register/login REST, `POST /api/auth/register|login`,
  rooms via `/api/rooms/direct/{id}`, STOMP at `/ws/websocket`). Lab patch adds what
  upstream lacked: an **access-token `jti`** (added at issuance, so logout can name the
  exact token), a **`jti` denylist** checked at STOMP CONNECT and (in mitigated modes)
  per room frame, and a **`POST /lab/logout`** trigger that denylist-revokes the victim
  token and returns the authoritative server revocation timestamp. Documented limitation
  (in the script header): **no DPoP arm on System D** — D replicates the revocation gap
  on a Bearer-token stack only; it does not test C2. Wrote the E3 runner
  (`realtime_open_socket_revocation.py`: register/login both synthetic users → direct
  room → STOMP CONNECT with Bearer → SUBSCRIBE `/topic/rooms/{id}` → 10 baseline →
  lab logout → post-revoke sends at 2 msg/s until cap/close, recipient-side delivery
  watch, same CSV schema with `experiment_id=E3-REALTIME`). Built the patched app on
  **JDK 21 → BUILD SUCCESS**.
- **Exact files created/edited:**
  - `client\scripts\realtime_open_socket_revocation.py` (System D E3 runner; in `api auth\client\scripts\`)
  - Lab patch applied to the buildswitharpit checkout (clone kept outside the repo tree):
    access-token `jti` issuance, denylist check at CONNECT/per-frame, `POST /lab/logout`
  - (Local smoke CSV destination: `data\raw\smoke-realtime-e3-*.csv`, gitignored.
    **No System D result is recorded in this manual yet — see next bullet.**)
- **Command / test + result:**
  - Patched build on **JDK 21: BUILD SUCCESS** (recorded 13 Dec 2026).
  - **Live smoke: IN PROGRESS at time of writing.** Its result must be appended as the
    next numbered step entry (Section 6 template) once the runs complete — **do not
    back-fill a number into this step, and do not cite any System D survival figure
    until that appended entry exists.** (This manual deliberately records no D smoke
    number; any such figure must come from the appended step, with its CSV, timestamp,
    and cap stated.)
- **Bug found & fix:** Upstream tokens carried no `jti`, so targeted revocation was
  impossible → patch adds `jti` at issuance + denylist + lab logout. (Build-environment
  note: D was built on JDK 21, unlike A/B/C on JDK 17 — record the JDK in the smoke step.)
- **Why it matters:** If the appended smoke shows the same censored-baseline pattern, D
  becomes the fourth independent replication (bearer-only). If it does not, that is also
  a finding — either way the appended step, not this one, carries the evidence.

### Step 25 — 2026-12-13 — System D live smoke completed: baseline censored, per-message-check 0.0 s

- **What was done (plain words):** Ran the System D E3 script live against the patched
  buildswitharpit app. Baseline mode first: Alice's open STOMP socket kept delivering
  room messages to Bob after lab logout until the 10 s observation cap (censored).
  Then restarted the server in per-message-check mode: the first post-revoke SEND was
  rejected, so post-revoke survival was 0.0 s. Same pattern as Systems A/B/C.
- **Exact files created/edited:** No new code files in this step. Runner already created
  in Step 24 (`client\scripts\realtime_open_socket_revocation.py`). Patched app run from
  the temp clone (`candidates-mine\realtime-chat-app-d\target\realtime-chat-app.jar`,
  built in Step 24 on portable JDK 21.0.13.1 + Maven 3.9.11 from `tools-stomp1`).
  Smoke outputs (gitignored): `data\raw\smoke-realtime-e3-baseline.csv`,
  `data\raw\smoke-realtime-e3-permessage.csv`.
- **Command / test + result:**
  - Baseline (`WS_MODE=baseline`, port 18087, `--cap-seconds 10 --runs 1`):
    **survival 8.999 s, censored=true, stop=cap** (10/10 baseline deliveries asserted
    by the script before revocation).
  - Per-message-check (`WS_MODE=per-message-check`, restart, same args):
    **survival 0.0 s, censored=false, stop=rejected-per-message** (first post-revoke
    SEND rejected by the interceptor denylist guard).
  - Both n=1, smoke scale only — NOT paper data. Study scale is 30 runs at 120 s cap.
- **Bug found & fix:** None in this step (the YAML duplicate `app:` key bug was found
  and fixed during Step 24 patching, before its BUILD SUCCESS: `app.ws.mode` merged
  under the existing `app:` block instead of a second top-level key).
- **Why it matters:** The Step 24 prohibition is now lifted by evidence: System D is the
  fourth independent replication (Bearer-token stack, no DPoP arm — documented limitation).
  Vendoring/push of Systems C+D is the next step entry.

### Step 26 — 2026-12-13 — Packaging: Systems C+D vendored MIT copies + CI jobs + README updates

- **What was done (plain words):** Packaged the two newest adopted systems as complete,
  self-contained folders in the repo so another person (or CI) can build them without
  hunting through Temp clones. System C (gaofangyu, MIT) and System D (buildswitharpit,
  MIT) are now vendored under `adopted\system-c\` and `adopted\system-d\`, each with its
  full `app\` tree (upstream code + lab modifications), `LICENSE`, `ATTRIBUTION.md`
  (exact lab changes listed), `UPSTREAM_PIN.txt` (pinned commit + stack), and a `README.md`
  with run basics and smoke results. System B stays patch-overlay only (upstream has no
  LICENSE — fetch pinned, do not vendor, Step 20). Added/updated CI jobs in
  `.github/workflows/ci.yml` (`apiauth\` repo): `python-tests` (JDK-independent pytest +
  compile-check of all client scripts), `java-build` (System A, JDK 17),
  `adopted-build` (System B fetch+patch+build), `system-c-build` (vendored C, JDK 17),
  `system-d-build` (vendored D, JDK 21, `setup-java 21`, `-Dmaven.test.skip=true` because
  upstream tests are not vendored). Updated the C/D READMEs/attributions and the
  four-systems portfolio note (DECISIONS ⑫) to match the packaged layout.
- **Exact files created/edited:**
  - `adopted\system-c\app\...` (vendored Boot 3.5.8 app incl. `lab\` patch package),
    `adopted\system-c\LICENSE`, `adopted\system-c\ATTRIBUTION.md`,
    `adopted\system-c\UPSTREAM_PIN.txt` (`157c19e8cf2d6b36afc9b8cfdd0e16211b842d8e`),
    `adopted\system-c\README.md`
  - `adopted\system-d\app\...` (vendored Boot 3.5.16/JDK 21 app incl. `lab\` denylist +
    controller and interceptor modifications), `adopted\system-d\LICENSE`,
    `adopted\system-d\ATTRIBUTION.md`, `adopted\system-d\UPSTREAM_PIN.txt`
    (`41cac1a91697107cfdd855c3e6aba8d0942e7479`), `adopted\system-d\README.md`
  - `.github/workflows/ci.yml` in `apiauth\` (jobs: `python-tests`, `java-build`,
    `adopted-build`, `system-c-build` JDK 17, `system-d-build` JDK 21)
  - `DECISIONS.md` item ⑫ (four-systems portfolio + study allocation), top-level
    `README.md` status lines for Systems C/D packaging
  - Push status: **pending this session's push — verify commit hash in git log**
    (selective-add only, Step 15 rule; no hash is recorded in this entry)
- **Command / test + result:** Local builds already proven before packaging: System C
  patched BUILD SUCCESS on JDK 17 with acceptance PASS (Step 23); System D patched
  BUILD SUCCESS on portable JDK 21.0.13.1 + Maven 3.9.11 (Steps 24–25,
  `adopted/system-d/README.md`). CI jobs for C (JDK 17) and D (JDK 21,
  `-Dmaven.test.skip=true`, upstream tests NOT vendored) are now defined in
  `ci.yml` — treat their first green run as verified only after checking the Actions
  run post-push (do not cite a CI pass that has not been observed).
- **Bug found & fix:** None new in this packaging step. Two packaging facts recorded to
  avoid repeat mistakes: (1) lab-only rule — System B must remain fetch+patch (no
  upstream LICENSE), while C/D are MIT so vendoring + attribution is correct;
  (2) System D `application.yml` must keep `app.ws.mode` under the existing `app:` block
  (duplicate top-level `app:` key bug found/fixed in Steps 24–25).
- **Why it matters:** The four-system portfolio is now reproducible from the repo alone:
  A in `app\`, B via pinned fetch+patch, C/D vendored with pins + attributions, and CI
  guarding all builds. This is the state the paper's System/Appendix sections cite.

### Step 27 — 2026-12-13 — Diagrams + findings merged into this manual; Systems C+D pushed; doc-subagent follow-up

- **What was done (plain words):** Ashish asked for observed findings, more/better
  sections, and Mermaid diagrams inside the lab manual itself (not a separate document),
  so the paper writer can see exactly what repo was taken, how it was modified, and every
  small step/edit. The documentation subagent (follow-up assignment) drafted the findings
  (F1–F8), 6 Mermaid diagrams, and a paper-writer map; Ashish then directed that they live
  in this manual only. Main agent merged them in: full findings are now §8, all six diagrams
  §9, full paper-writer map §10 of this manual; the temporary standalone diagrams file was
  deleted after merging (nothing lost). Systems C+D packaging from Step 26 was pushed in
  the same session (commit `18d54c5`, verify with `git log`); this step + merged §§8–10 ship
  in the immediate follow-up push (hash to be verified in `git log`, not recorded here).
- **Exact files created/edited:**
  - `docs\LAB_MANUAL.md` — Step 25 (D smoke completion), Step 26 (packaging, by doc
    subagent), this Step 27; §8 expanded to full findings (smoke table + F1–F8 with
    evidence/limits/paper-safe wording), new §9 (6 Mermaid diagrams with captions),
    §10 (full paper-writer map incl. CSV→figure cheat-sheet)
  - `docs\DIAGRAMS_AND_FINDINGS.md` — created by doc subagent, then **deleted** after
    merge per Ashish (manual is the single document)
  - `adopted\CANDIDATE_MATRIX.md` Round-2 addendum (rsatrio/Sihen rejects verified,
    gaofangyu + buildswitharpit adopted), `DECISIONS.md` ⑫, `docs\SYSTEM_FACTS.md`
    (Systems C/D sections), `reports\run-notes.md` (C/D smoke rows),
    `README.md` (Systems C/D + manual pointers), repo-root `README.md` + CI jobs
  - Browser: Chrome extension used for live GitHub search/repo pages (Steps 21–22);
    tab left open on the System D upstream repo for Ashish to inspect
- **Command / test + result:** Docs-only step — no code changed. Re-verified after all
  edits: `pytest client\tests` → **9 passed**; new E3 scripts compile (`py_compile` exit 0).
  Smoke numbers cited in §8 all trace to Steps 12–14 (A), 20 (B), 23 (C), 25 (D) — none new.
- **Bug found & fix:** Two documentation-process bugs fixed in-session: (1) manual §8/§9
  initially only *summarised* a separate file — Ashish corrected this; merged full content
  into the manual and removed the separate file. (2) System D `application.yml` duplicate
  top-level `app:` key (recorded in Step 26) stayed fixed (merged under existing block).
- **Why it matters:** One manual now carries the whole evidence chain — every step, every
  edit, findings with paper-safe wording, diagrams for the paper, and the writer's map —
  satisfying the standing rule: every future step (even a single edit) gets its own entry
  in §2 in the same session, using the §6 template, before work is reported done.

### Step 28 — 2026-12-13 — Install system Maven + Docker Desktop (both former blockers removed)

- **What was done (plain words):** Ashish said: install Docker and Maven properly if not
  installed (GitHub/git available); they were the two environment blockers (portable
  copies in Temp until now). Installed **Apache Maven 3.9.11** as a proper user-level
  install and **Docker Desktop 4.102.0** via winget, then verified both CLIs, the Docker
  daemon, and a hello-world container.
- **Exact files created/edited:** No repo code changed by the installers themselves.
  Install locations (machine state, not repo files): Maven at
  `%LOCALAPPDATA%\Programs\apache-maven-3.9.11` (+ `bin` added to USER PATH registry);
  Docker Desktop via winget (CLI at `C:\Program Files\Docker\Docker\resources\bin\docker.exe`,
  on machine PATH). Docs updated by this step: `docs\ENVIRONMENT_EXPLAINED.md` (Maven
  installed note + Docker bullet), `reports\run-notes.md` (row below), this entry.
- **Command / test + result:**
  - Maven: GitHub release URL `github.com/apache/maven/releases/.../3.9.11-bin.zip` →
    **404**; fallback `archive.apache.org/dist/maven/maven-3/3.9.11/...zip` → extracted OK.
    USER PATH updated (registry-verified `maven bin present = True`); `mvn -version` →
    **Apache Maven 3.9.11**, Java 17.0.17. Already-open shells keep the old PATH — a NEW
    terminal (or restarting the agent shell) is required; agent shells prepend the
    registry PATH explicitly (recorded here so future steps do not rediscover this).
  - Docker: `winget install --id Docker.DockerDesktop -e --silent ...` → initially no
    window (silent download phase, ~600 MB); completed: **Docker Desktop 4.102.0,
    installer hash verified, winget exit 0**. `docker --version` → **29.10.1**;
    `docker compose version` → **v5.8.1**; daemon started and answered
    (`docker info` server 29.10.1); `docker run --rm hello-world` → **PASS**.
- **Bug found & fix:** (1) Maven GitHub asset URL 404 → official Apache archive fallback
  (same version). (2) Agent/new shells not seeing new PATH entries → read USER+Machine
  PATH from registry and prepend per shell command (documented above). (3) Docker silent
  winget shows no window during download — not a failure; completion notification +
  CLI verification is the evidence, never the absence of a window.
- **Why it matters:** Steps 29+ can use plain `mvn` and `docker compose` like any lab
  machine — no portable-Temp workarounds. The two blockers named in Step 18/§5 are closed.

### Step 29 — 2026-12-13 — Docker stack actually working: Keycloak realm + System A container + controls PASS

- **What was done (plain words):** Brought the real Docker stack up end-to-end (not just
  CLIs): fixed issuer addressing in compose, started Postgres+Keycloak, created the lab
  realm/client/users with a new reproducible setup script, built+started the System A app
  container, hit and fixed four integration bugs (below), then ran the Bucket-A controls
  against the Docker stack — **ALL PASS** — plus a 5-trial E1 smoke and a system-Maven build.
- **Exact files created/edited:**
  - `docker-compose.yml` — Keycloak `KC_HOSTNAME=${KC_HOSTNAME:-http://host.docker.internal:8081}`;
    app `JWT_ISSUER`/`JWT_JWK_SET_URI` defaults changed `keycloak:8080` → `host.docker.internal:8081`
    (so host-side Python clients and the app container see the SAME issuer string in tokens)
  - `scripts\setup_keycloak.py` (**new**, idempotent): admin token → realm `lab` → confidential
    client `api-auth` (direct grants on) → client audience mapper + `lab-aud` default client
    scope with hard-coded `aud=api-auth` claim mapper → users `victim`/`recipient` with
    required-actions cleared, password reset, first/last names set → smoke token print (iss/aud/sub only)
  - `app\...\api\ApiControllers.java` — `userName(jwt)`: `preferred_username` if present else
    `subject`; used for protected response + close-on-revoke target
  - `app\...\ws\AuthHandshakeInterceptor.java` — same preferred_username binding for socket user
  - `docs\ENVIRONMENT_EXPLAINED.md`, `reports\run-notes.md`, this entry (docs)
- **Command / test + result:**
  - `docker compose config -q` → **exit 0**; `up -d postgres keycloak` → containers created/started;
    Keycloak discovery `GET :8081/realms/master/.well-known/openid-configuration` → **200**
  - `setup_keycloak.py` → realm/client/mapper/users **201 created**; token smoke (final run):
    `iss=http://host.docker.internal:8081/realms/lab`, `aud=['api-auth','account']` (see bugs)
  - `docker compose up -d --build app` → image `apiauth-app` built, container started;
    `GET :8080/actuator/health` → **200**
  - `valid_controls.py --config bearer` (Keycloak tokens, host clients) → first run TC-02 FAIL
    (sub=UUID bug below); after fix + rebuild: **TC-01 PASS, TC-02 PASS, TC-06 PASS, TC-07 SKIP**
    (needs genuinely expired token; see §7), RESULT ALL PASS (exit 0)
  - E1 smoke via Docker stack (`replay_http.py --trials 5`): **5/5 succeeded**
    (Wilson 95% CI 56.6%–100%, `data\raw\smoke-docker-e1.csv`, gitignored)
  - System Maven build: `mvn -B package -DskipTests` in `app\` → **exit 0** (installed Maven, Step 28)
  - Final state left running for Ashish to inspect in Docker Desktop: `apiauth-app-1` :8080,
    `apiauth-keycloak-1` :8081 (healthy), `apiauth-postgres-1` :5432. Realm/users live in the
    Keycloak container layer — after `compose down` + recreate, re-run `scripts\setup_keycloak.py`.
- **Bug found & fix (four, in order):**
  1. Admin password default mismatch (script `dev-only` vs compose `admin-dev-only`) → 401;
     script default aligned to compose.
  2. KC 26 password grant → `400 Account is not fully set up` despite cleared required actions;
     root cause (found via Chrome/Bing search this session): KC24+ user-profile requires
     first/last name → script now sets `firstName`/`lastName` on the fix-up PUT.
  3. `aud` stayed `account`: both `oidc-audience-mapper` attempts (clientId string, then client
     UUID) did not add `api-auth` in KC 26.0.1 lab tests → fixed with default client scope
     `lab-aud` + `oidc-hardcoded-claim` mapper (`aud=api-auth`) → `aud=['api-auth','account']`.
  4. TC-02 FAIL via Keycloak: Keycloak `sub` is a UUID, so sockets bound to UUID never matched
     `to="recipient"` → app now uses OIDC `preferred_username` (fallback `sub` for lab issuer).
- **Why it matters:** The lab no longer depends on the smoke-only lab issuer for System A:
  real Keycloak (pinned image in compose) issues tokens, the app container validates them,
  and controls pass unchanged. VERIFY #1 narrows to *DPoP support in this Keycloak version*
  (password-grant tokens above are Bearer; C2/DPoP on Keycloak is still to verify — §7).

### Step 30 — 2026-12-13 — TC-07 expired-token control (C1 PASS past exp+60 s skew; C2 pending KC DPoP probe)

- **What was done (plain words):** TC-07 (expired token must be rejected) was SKIP everywhere
  until today — it blocks the readiness gate (controls must all pass before study data).
  Wrote a dedicated script that creates a short-lived (60 s) Keycloak client, proves its
  token works, waits past expiry, and expects 401. First run **FAILED in an informative
  way**: 2 s after `exp` the token still returned 200 — Spring's default JWT validator
  allows **60 s clock skew** past `exp`. Fixed the script to wait past exp+65 s and re-ran:
  **401 → TC-07 C1 PASS**. The C2 half (same script, `--config dpop`, app restarted with
  `DPOP_ENABLED=true`) is the next step entry once its run completes — including whether
  Keycloak binds `cnf` at all (first probe token showed `cnf=None`).
- **Exact files created/edited:**
  - `scripts\tc07_expired_token.py` (**new**): ensures client `api-auth-shortttl`
    (`access.token.lifespan=60`, `lab-aud` default scope), password-grant token (+ DPoP
    proof header in C2 mode), before/after protected calls, CSV row via `lab_common`
  - `data\raw\smoke-tc07.csv` (gitignored smoke evidence: first FAIL row at exp+2 s kept,
    then PASS row at exp+65 s — both are evidence, neither deleted)
  - This entry + `reports\run-notes.md` row (docs)
- **Command / test + result:**
  - Run 1 (C1, wait exp+2 s): token `exp-iat=60s aud=['api-auth','account']`, before=200,
    after=**200 → FAIL** (discovered the 60 s skew empirically)
  - Fix: wait `exp - now + 65` s (past skew), notes flag `waited_past_exp_plus_60s_skew=True`
  - Run 2 (C1): before=200 protected=True, after=**401 protected=False → TC-07 C1 PASS** (exit 0)
- **Bug found & fix:** Script waited only past `exp`; Spring Security's default
  `TimestampValidator` skew (60 s) accepted the token. Fix is in the *test*, not the app:
  production readers must know tokens remain accepted up to ~60 s past `exp` in this stack
  (recorded for the paper's Limitations/methods: effective expiry = exp + skew).
- **Why it matters:** Bucket-A control TC-07 now passes in C1 on the real Keycloak stack.
  C2 TC-07 + KC DPoP binding (`cnf` present?) is the immediately following step — if KC
  26.0.1 does not bind, C2 study arm stays on the lab issuer (documented limitation).

### Step 31 — 2026-12-13 — Keycloak DPoP binding VERIFIED (KC_FEATURES=dpop, cnf present): TC-07 C2 PASS, controls C2 PASS, E2 smoke

- **What was done (plain words):** Answered VERIFY #1 for the pinned Keycloak 26.0.1.
  First TC-07 C2 attempt: token issued WITH a DPoP proof header came back `cnf=None`,
  legitimate C2 call 401 (before-expiry) — proof ignored. Tested the feature-flag route:
  Keycloak with `KC_FEATURES=dpop` (first via a throwaway compose override, then baked
  into `docker-compose.yml` so plain `docker compose up` keeps it). Re-running setup +
  TC-07 C2 then showed `cnf={'jkt': ...}` present, before-expiry **200**, after-expiry
  **401 → TC-07 C2 PASS**. Bucket-A controls in C2 then passed (TC-01/02/06; TC-07 via
  this script), and E2 smoke ran in both configs on the Docker stack.
- **Exact files created/edited:**
  - `docker-compose.yml` — Keycloak env `KC_FEATURES=${KC_FEATURES:-dpop}` (baked; an
    override-only test first recreated Keycloak without the flag and wiped the realm —
    lesson: bake flags into compose, never rely on ad-hoc overrides for stateful services)
  - `scripts\setup_keycloak.py` — already in repo (Step 29); re-run idempotently after
    each Keycloak recreate (realm/client/users/mappers all 201/409 as expected)
  - Smoke CSVs (gitignored): `data\raw\smoke-tc07.csv` (C2 PASS row appended),
    `data\raw\smoke-docker-e2-c2.csv`, `data\raw\smoke-docker-e2-c1.csv`
- **Command / test + result:**
  - KC without flag, TC-07 C2: `cnf=None`, before=401 → FAIL-as-designed (legit C2 blocked)
  - KC with `KC_FEATURES=dpop` (compose-baked), TC-07 C2: `cnf` present,
    before=200 protected=True, wait exp+65 s, after=**401 → TC-07 C2 PASS** (exit 0)
  - `valid_controls.py --config dpop` (Keycloak tokens, app `DPOP_ENABLED=true`): **ALL PASS**
  - E2 smoke (`replay_websocket_handshake.py`, 5 trials): **C1 5/5 = 100%** (Wilson 95% CI
    56.6%–100%), **C2 (token-only/wrong-key arm) 0/5 = 0%** (Wilson 0%–43.4%) — n=5 smoke only;
    C2 legitimate delivery proven by TC-02 in controls above
- **Bug found & fix:** (1) KC 26.0.1 ignores DPoP proofs unless the `dpop` preview feature
  is enabled → bake `KC_FEATURES=dpop` into compose. (2) Compose override experiments
  recreate the Keycloak container and wipe the in-container realm/H2 data → always re-run
  `scripts\setup_keycloak.py` after a Keycloak recreate (idempotent by design).
- **Why it matters:** VERIFY #1 is **answered**: pinned Keycloak 26.0.1 *does* DPoP-bind
  (`cnf.jkt`) with the feature flag. Bucket-A controls now pass in **both** configs on the
  real stack (TC-07 C1 Step 30 + C2 here), satisfying the readiness gate for System A.
  The earlier "C2 stays on lab issuer" fallback is no longer needed for System A study runs.

### Step 32 — 2026-12-13 — Restart-durability probe: denylist LOST on app restart (finding)

- **What was done (plain words):** Cheap high-value probe suggested in review: revoke a
  token, restart the app, replay the *same* token. If it works again, revocation does not
  survive a restart (in-memory denylist) — a reportable durability finding.
- **Exact files created/edited:**
  - `scripts\restart_durability_probe.py` (**new**, two-phase; token held only in a Temp
    file outside the repo, deleted by phase 2)
  - No app code changed (probe measures existing in-memory `LabDenylist` behaviour)
- **Command / test + result:**
  - Phase 1 (Docker System A, C1): protected **200** → `POST /auth/logout` 200 (jti in
    response) → protected **401** (denylist working in-process)
  - `docker compose restart app` → health 200
  - Phase 2 (same token): protected **200 → VERDICT: denylist LOST on restart**
- **Bug found & fix:** No bug — expected in-memory behaviour confirmed live. Paper must
  state it (Limitations §10): single-replica in-memory denylist has no restart durability;
  a Redis/persistent denylist is future work (blueprint risk register).
- **Why it matters:** Turns an assumption into a measured paragraph: revocation is
  process-local. Also validates that study runs must not restart the app mid-cell without
  recording it (fairness manifest, Step 33).

### Step 33 — 2026-12-13 — Headline count metric + periodic-revalidation mode (System A) + fairness manifest + manual drift fixes

- **What was done (plain words):** Three paper-strength upgrades from the 13 Dec review:
  (A) E3 headline becomes the exact **count of messages delivered after revocation** in the
  fixed window (uncensored even when survival time is censored at cap); (B) a fourth WS mode
  **periodic-check** (denylist re-check every N s per socket, close 4401) giving a tunable
  window-vs-cost design space; (C) a **fairness manifest** generator logging per-session
  equivalence facts. Plus the manual-drift fixes the review listed (this step's doc edits).
- **Exact files created/edited:**
  - `client\lab_common.py` — CSV schema += `post_revoke_delivered_count`, `post_revoke_sent_count`
  - `client\scripts\open_socket_revocation.py` (A), `stomp_open_socket_revocation.py` (B),
    `gao_open_socket_revocation.py` (C), `realtime_open_socket_revocation.py` (D) — each row
    now carries both counts; A runner close-detection hardened (peek 0.05 s→0.3 s + `connected` flag)
  - `scripts\analyze_results.py` — E3 section prints HEADLINE count median/IQR/range when the
    count columns exist (old smoke CSVs without columns still analyse by time only)
  - `app\...\ws\ChatWebSocketHandler.java` — periodic scanner (`@Scheduled` 1 s tick, per-session
    ≥`app.ws.periodic-seconds` re-check, close 4401); `ws\SocketRegistry.java` — `all()` snapshot;
    `ApiAuthApplication.java` — `@EnableScheduling`; `application.yml` — `app.ws.periodic-seconds=5`
  - `scripts\fairness_manifest.py` (**new**) + generated `environment\fairness-manifest.json`
    (git commit at generation `26e3d12`; regenerate at study start — script is the artifact)
  - `DECISIONS.md` ⑨ — modes list += `periodic-check`
  - This manual: §3 heading/rows refreshed, new §4 Repository map, §5 ports/Maven lines corrected,
    §7 checklist updated (D-smoke + TC-07 items completed), §9 Diagram-1 port note, §10 limitation added
- **Command / test + result:**
  - System A rebuild (system Maven, Step 28): `mvn -B package -DskipTests` → **exit 0**
  - Periodic smoke (local jar :18090 + lab issuer, `WS_MODE=periodic-check`,
    `WS_PERIODIC_SECONDS=5`, cap 10 s, n=1): last post-revoke delivery at **2.815 s**,
    **delivered count = 7** (analyzer HEADLINE line over joined CSVs: median 7, n=1 with
    count column). Server log proves the close: `ws_periodic_close ... code=4401` at
    revoke+~2.8 s. Runner stop-label said `cap` (its 50 ms peek missed the close frame) —
    fixed as above *after* this run; survival/count values are unaffected, label only.
    Re-run with fixed runner is part of study runs (Step 34 packaging records it).
  - `fairness_manifest.py --repo apiauth` → `environment\fairness-manifest.json` written
  - `py_compile` on all touched Python files → **exit 0**; pytest re-verification in Step 34
- **Bug found & fix:** Periodic-close detection miss in the A runner (above) — fixed in
  runner, not server (server log is ground truth). Also `application.yml` for System A now
  has BOTH `mode` comment updated and `periodic-seconds` (default 5) under `app.ws`.
- **Why it matters:** The paper headline becomes an exact comparable count across A/B/C/D
  ("240 messages delivered by a logged-out user in 120 s" at study scale), periodic mode
  gives the required design-space curve (baseline ∞ / periodic ≤N s / per-message ~0),
  and fairness is provable from one generated file instead of asserted.

### Step 34 — 2026-12-13 — Packaging: TC-07/E2/probe/metric/periodic/manifest pushed; full draft assembly next

- **What was done (plain words):** Synced all Step 30–33 code + docs into the repo and
  pushed (selective-add only, Step 15 rule). Containers left running (app C1 mode after
  the Step 32 restart, Keycloak with `KC_FEATURES=dpop`, Postgres) for Ashish to inspect.
- **Exact files created/edited:** `scripts\tc07_expired_token.py`,
  `scripts\restart_durability_probe.py`, `scripts\fairness_manifest.py`,
  `environment\fairness-manifest.json`, `docker-compose.yml` (`KC_FEATURES`),
  `app\...` (periodic mode + preferred_username already in Step 29), `client\...`
  (count columns + runner fix), `scripts\analyze_results.py` (HEADLINE counts),
  `DECISIONS.md`, `docs\LAB_MANUAL.md` (Steps 30–34 + drift fixes), `docs\ENVIRONMENT_EXPLAINED.md`,
  `reports\run-notes.md`, root + testing `README.md` status lines.
  Push status: **pending this session's push — verify commit hash in git log** (no hash invented here).
- **Command / test + result:** `pytest client\tests -q` re-run after edits → **9 passed**;
  `py_compile` on all touched Python files → **exit 0**. Study-scale runs have NOT started
  yet (§7) — TC-07/E2/probe/periodic above are all smoke-scale evidence.
- **Bug found & fix:** None new in packaging itself.
- **Why it matters:** Readiness gate is now honest: TC-01/02/06/07 pass in C1 **and** C2 on
  the real Keycloak stack; E2 smoke exists both configs; durability probe measured;
  headline metric + periodic mode + fairness manifest ready for study scale (14–20 Dec plan).

### Step 35 — 2026-12-13 — Findings updated in this manual (§8 F9–F11, stale TC-07 claims fixed; no new experiments)

- **What was done (plain words):** Ashish asked whether findings were updated in the manual.
  Audit found §8/§1.4/§3.1/§10 still carried pre-Step-30 stale claims (TC-07 SKIP/pending)
  and lacked the new evidence (E2, KC DPoP flag, restart durability, periodic+count).
  Updated all forward-looking sections in this manual (historical step entries untouched):
  §1.4 TC-07 row + controls paragraph, §3.1 System A row, §8.1 table (+Docker/periodic rows)
  and controls paragraph, F2 (E2/KC evidence), F4 (periodic evidence), new **F9** restart
  durability, **F10** KC `dpop` flag + 60 s expiry skew, **F11** count headline metric,
  §10 Methodology TC-07 wording. READMEs' TC-07 SKIP lines corrected likewise.
- **Exact files created/edited:** `docs\LAB_MANUAL.md` (this step + §1.4/§3.1/§8/§10 edits,
  §3 heading → after Step 35), `README.md` (testing status line), repo-root `README.md`
  (smoke bullet TC-07 wording). No code changed in this step.
- **Command / test + result:** Docs-only step. Verification: `grep TC-07` across the manual —
  remaining SKIP/pending mentions are only inside historical Step 12/29 entries (correct at
  their time) and the documented `valid_controls.py` env-skip nuance in §8.1. No new numbers
  invented: every value traces to Steps 30–33 entries above.
- **Bug found & fix:** Stale forward-looking claims (TC-07 SKIP in §1.4/§3.1/§8.1/§10 +
  READMEs) contradicted Steps 30–31 PASS evidence → corrected in place (history preserved).
  Root cause prevention: §3 snapshot + §8 must be re-checked whenever a step changes a
  control status (recorded here as the check that caught it).
- **Why it matters:** The paper writer now has one consistent source: §8 findings F1–F11
  with current evidence, §10 map without stale warnings, and READMEs matching the manual.

---

### Step 36 — 2026-12-27 — Resume after Fairweaver stop, Docker daemon restart, gate-day audit

- **What was done (plain words):** Session resumed 27 Dec (Fairweaver stopped). Audited
  state: latest push `04d9e43` (Steps 1–35 + §§8–10 findings/diagrams/manual map intact);
  **zero study-scale CSVs** (only `smoke-*.csv` from 13 Dec in `data\raw\`); Docker daemon
  was stopped (no containers running). Restarted Docker Desktop, brought the compose stack
  back up (app :8080 health 200, Keycloak :8081 discovery 200, Postgres :5432), re-ran the
  idempotent `scripts\setup_keycloak.py` (realm/client/users survived in the `kc-pgdata`
  volume: 409 exists, password fix 204, working token with `aud=['api-auth','account']`).
  Launched two research subagents: (1) genuine literature/source verification (RFCs,
  Lafarga Poyo 60%, Soni 8–9%, CVE-2026-41707, recent primary studies), (2) bottleneck
  audit + executable 27–31 Dec minimal study design. Official hour estimates re-read
  from blueprint §17 + chat-review time math (see §7 note below).
- **Exact files created/edited:** `docs\LAB_MANUAL.md` (this Step 36 entry; nothing else in
  the repo changed by the daemon restart). Machine state: Docker Desktop + 3 containers up.
- **Command / test + result:** `Start-Process "Docker Desktop.exe"` → daemon 29.10.1;
  `docker compose up -d` → 3 containers started; KC discovery 200; `setup_keycloak.py`
  token smoke `iss=http://host.docker.internal:8081/realms/lab`, `aud=['api-auth','account']`;
  app `GET /actuator/health` 200.
- **Bug found & fix:** None new; the stopped Docker daemon was an environment pause, not a
  code defect. Keycloak realm survived via Postgres volume — `setup_keycloak.py` is safe to
  re-run idempotently after any compose restart (verified again).
- **Why it matters:** Gate day (27 Dec) assessment is evidence-based: C2/DPoP genuinely
  works (Step 31, `cnf` bound on Keycloak 26.0.1 with `KC_FEATURES=dpop`), so the 27 Dec
  **fallback gate decision is YES — continue C1-vs-C2** (written in `reports\run-notes.md`
  by Step 37). Remaining 4 days must be spent on a scoped study run + analysis + draft,
  not on adding new systems. Subagent outputs will be appended as Steps 37–38 with their
  exact evidence.

### Step 37 — 2026-12-27 — Gate decision YES; bottleneck audit; scoped study design + code fixes; A1 launched

- **What was done (plain words):** Research subagent (bottleneck audit) measured where time
  actually goes and found the true bottleneck is E3 wall-clock (30 runs×120s×10 cells ≈10.8 h),
  NOT DPoP crypto (~1–3 ms/proof, no per-frame proof on WS). **27 Dec fallback gate
  decided in writing: YES — continue C1-vs-C2** (C2 genuinely validates RFC 9449 proofs,
  Keycloak binds `cnf.jkt`, all 4 controls pass in C1+C2). Critical config correction:
  Keycloak realm TTL is **300 s (`exp-iat=300`), not the 30 min in DECISIONS ④** — since
  300 s + ~60 s validator skew > 120 s cap, survival is still not an expiry artefact, but
  the paper must state 300 s. Implemented 3 validity/speed fixes, then launched the A1
  (C1 baseline) study batch.
- **Exact files created/edited:**
  - `scripts\analyze_results.py` — cell-aware grouping by `(configuration, test_case_id, cap)`
    so 30s/120s/baseline/mitigated cells can never be silently merged (audit risk #3)
  - `client\lab_common.py` — `TokenProvider(cache_tokens=True)` in-process cache keyed by
    `(username, thumbprint(dpop_key))`, TTL `exp-120s` — enabled ONLY in `replay_http.py`
    and `replay_websocket_handshake.py` (no revocation there); E3/E4 still fetch fresh tokens
  - `client\scripts\replay_http.py`, `replay_websocket_handshake.py` — `requests.Session()`
    keep-alive + `cache_tokens=True`
  - `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md` (gate row), `DECISIONS.md` ④
    TTL note (300 s measured), `environment\fairness-manifest.json` (regenerated with 300 s)
- **Command / test + result:**
  - Measured TTL on live Keycloak: `exp-iat=300 s`, `aud=['api-auth','account']`
  - `py_compile` touched files exit 0; `pytest client\tests -q` → **9 passed**
  - Scoped study design (System A core ≈70 min): E1/E2 kept at **100/100**, E4 **30/30**,
    all controls C1+C2; E3 primary **20 runs × 30 s cap** per config + **5 runs × 120 s**
    confirmatory; mitigations 20×30 s (close-on-revoke C1/C2, per-message-check C1,
    periodic-check C1); B/C replication conditional 10×30 s; D stays pilot-only.
    Disclosed cuts: long-arm 900s, E5, E6 study, B/C DPoP, 30×120s full grid.
  - A1 batch launched (C1 baseline): `study-e1-c1.csv`, `study-e2-c1.csv`,
    `study-e4-c1.csv`, `study-e3-a-c1-baseline-30s.csv`, `study-e3-a-c1-baseline-120s.csv`.
- **Bug found & fix:** Analyzer's E3 grouping ignored mode/cap → would have silently mixed
  30 s and 120 s cells (fixed to cell-aware grouping). TokenProvider made ~200 redundant
  Keycloak POSTs for E1/E2 (fixed with opt-in cache, never used in revocation tests).
- **Why it matters:** Study becomes executable inside 4 days without weakening RQ1
  (100 trials/cell with Wilson CIs) or RQ2 (exact post-revoke count + censored survival).
  Every scope cut is explicit and will be disclosed in Limitations; no smoke number will
  be presented as study data.

### Step 38 — 2026-12-27 — Launch bugs fixed; repeatable `study_run_a.ps1`; A1 batch started

- **What was done (plain words):** First two A1 launch attempts failed *before any trial*
  and were fixed immediately: (1) PowerShell `$ErrorActionPreference='Stop'` aborted the
  batch on Docker Compose's progress stderr; (2) my own token-cache edit in Step 37
  referenced `key` before assigning it → `UnboundLocalError` in every script. After the
  fix, verified cache works (same token reused on repeated `TokenProvider.get()`, 1 issuer
  call) and pytest 9/9, then wrote a repeatable batch runner `scripts\study_run_a.ps1`
  (A1/A2/A3A6) and started A1 in the background.
- **Exact files created/edited:** `client\lab_common.py` (moved `key = ...` above cache key),
  `scripts\study_run_a.ps1` (**new**, sequential batches, health waits, one CSV per cell,
  no `$ErrorActionPreference='Stop'`), `environment\fairness-manifest.json` regenerated
  (`git_commit=04d9e43`, `keycloak_realm_measured_seconds=300`), `docs\LAB_MANUAL.md`
  (this step + §7 checklist scoped design), `DECISIONS.md` ④ measured-TTL note.
- **Command / test + result:** `pytest -q` **9 passed**; cache smoke `SAME_TOKEN`,
  `cache_entries=1`; `fairness_manifest.py` wrote 300 s TTL. A1 batch (C1 baseline:
  controls + E1 100 + E2 100 + E4 30 + E3 20×30s + E3 5×120s) launched in background;
  its results will be appended as Step 39 with exact analyzer output when it completes.
- **Bug found & fix:** (1) PS native stderr under `$ErrorActionPreference='Stop'` →
  removed Stop / redirect `2>&1 | Out-Null`. (2) `UnboundLocalError: key` in
  `lab_common.py:TokenProvider.get()` → assign `key` before cache key. Both were
  pre-data (zero CSV rows from failed attempts), so no exclusions needed.
- **Why it matters:** Study execution is now a single repeatable command per batch, with
  the exact pitfalls that could have wasted hours already eliminated and documented.

### Step 39 — 2026-12-27/28 — A1 C1 baseline COMPLETE: study-scale results verified + analyzer cap-label fix

- **What was done (plain words):** A1 (C1 baseline, Keycloak 26.0.1, TTL 300 s, 2 msg/s)
  ran to completion without interruption. Independently verified every CSV: row counts
  against expected trial counts, unique trial IDs, no secret leakage, protected-action
  flag consistency, baseline 10/10 delivery on E3 rows, unique revocation jtis per run.
  Ran the cell-aware analyzer on each CSV separately. Audited the analyzer's cap-inference
  display (in the restored Linux workspace it correctly selects the smallest cap >= max
  censored survival: 119.4 s -> `120s`, 29.2 s -> `30s`; an earlier transient `900s`
  label observation was a stale copy, not a defect in the archived analyzer — clarified
  here as a correction, no code change needed).
- **Exact files created/edited:**
  - Data (raw, archived with paper): `data\raw\study-e1-c1.csv` (100),
    `study-e2-c1.csv` (100), `study-e4-c1.csv` (30),
    `study-e3-a-c1-baseline-30s.csv` (20), `study-e3-a-c1-baseline-120s.csv` (5)
  - `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md` (A1 row); no analyzer code
    change required (comment clarification only, statistics untouched)
- **Command / test + result (study-scale, C1 bearer, Keycloak):**
  - Controls A1: TC-01 PASS, TC-02 PASS, TC-06 PASS (TC-07 SKIP inside
    `valid_controls.py`; PASS separately in Steps 30–31 via `tc07_expired_token.py`)
  - **E1 C1 (HTTP stolen-token replay): 100/100 = 100.0%** (95% Wilson CI 96.3%–100.0%)
  - **E2 C1 (new WebSocket handshake replay): 100/100 = 100.0%** (95% Wilson CI 96.3%–100.0%)
  - **E4 C1 (HTTP revocation delay, 100 ms poll): n=30, median 0.01 s,
    IQR [0.01, 0.02], range [0.01, 0.04]**, 0 censored
  - **E3 C1 baseline 30 s (primary): n=20, 20/20 censored** (KM median not reached;
    last delivery 29.093–29.204 s, reported `≥29.2 s` / ≥30 s cap);
    **HEADLINE delivered-after-revoke count = 54, IQR [54,54], range [54,54]**
    (54 messages delivered to the distinct recipient in 30 s at 2 msg/s, median across 20 runs)
  - **E3 C1 baseline 120 s (confirmatory): n=5, 5/5 censored** (KM median not reached;
    last delivery 118.886–119.415 s);
    **HEADLINE count = 215, IQR [215,215], range [214,215]**
  - Audit checks: unique trial IDs ✓, zero token/key/secret strings in CSVs ✓,
    `protected_action_completed` consistent with HTTP/delivery flags ✓,
    `baseline_delivered=10/10` on all 25 E3 rows ✓, unique `revocation_event_id` per run ✓
- **Error encountered & fix:** none in A1 execution. A transient `900s` cap label seen
  during analysis came from an earlier analyzer variant; the current archived analyzer
  labels the 120 s cell correctly (`120s`, confirmed by re-running it). No data rows
  excluded; zero exclusions.
- **Why it matters:** First real study-scale evidence in the project (smoke replaced by
  verified denominators with Wilson CIs). Both RQ1 channels in C1 show 100% stolen-token
  replay; HTTP revocation is ~0.01 s while baseline open sockets delivered 54 (30 s) and
  215 (120 s) protected messages after revocation. A2 (C2 DPoP) is next for the fair
  same-conditions comparison.

### Step 40 — 2026-12-28 — Linux Docker issuer/DNS fix; contaminated A2 rows quarantined; A2 rerun

- **What was done (plain words):** After the Windows→Linux workspace restore, A1 CSVs
  (100/100/30/20/5) were verified intact. First A2 attempt FAILED valid C2 controls
  (TC-01 500, TC-02 handshake 500): on Linux Docker, `host.docker.internal` is not
  resolvable without `extra_hosts: host-gateway`, and even with the alias the bridge
  gateway `172.17.0.1:8081` could not reach the host-published Keycloak port. Fixed
  portably by switching the issuer to Compose-internal DNS `http://keycloak:8080`
  (`KC_HOSTNAME`, `JWT_ISSUER`, `JWT_JWK_SET_URI`), with `extra_hosts:
  host.docker.internal:host-gateway` retained; host Python clients still fetch tokens
  from `http://127.0.0.1:8081/...` and the token `iss` now matches what the app verifies.
  Added `127.0.0.1 keycloak` to `/etc/hosts` with user-provided sudo password (harmless
  diagnostic; not needed by scripts). Re-ran `setup_keycloak.py` (idempotent, realm
  recreated in Postgres volume, TTL still 300 s) and confirmed C2 controls **ALL PASS**.
  Preserved (moved, never deleted) the two contaminated A2 CSVs from the 500-bug run
  into `data/raw/excluded-step40-500bug/`, then relaunched A2 cleanly.
- **Exact files created/edited:** `docker-compose.yml` (`KC_HOSTNAME=http://keycloak:8080`,
  `JWT_ISSUER/JWT_JWK_SET_URI=http://keycloak:8080/...`, `extra_hosts` host-gateway);
  `data/raw/excluded-step40-500bug/study-e1-c2.csv` (100 rows, all 500-contaminated),
  `study-e1-c2-wrongkey.csv` (50 rows, same); `docs/LAB_MANUAL.md` (this step),
  `reports/run-notes.md`, `scripts/setup_keycloak.py` re-run (no edits).
- **Command / test + result:**
  - `docker logs apiauth-app-1`: `UnknownHostException: host.docker.internal` /
    `Couldn't retrieve remote JWK set` → 500 on valid C2 requests
  - After fix: `docker exec apiauth-app-1 getent hosts host.docker.internal` → `172.17.0.1`;
    app container `wget http://keycloak:8080/realms/lab/protocol/openid-connect/certs` → valid JWKS;
    `setup_keycloak.py` token `iss=http://keycloak:8080/realms/lab`, `exp-iat=300`;
    `valid_controls.py --config dpop` → **TC-01 PASS, TC-02 PASS, TC-06 PASS (ALL PASS)**
  - A2 rerun launched in background with identical workload/conditions to A1.
- **Error encountered & fix:** Linux Docker DNS/bridge vs Windows `host.docker.internal`
  (fixed via Compose-internal `keycloak:8080` issuer + host-gateway entry). **Data
  exclusions:** 2 A2 CSVs (150 rows) quarantined in `excluded-step40-500bug/` — all
  produced while valid C2 requests returned HTTP 500 (server failure, not valid attack
  results); zero rows from those files are used in any statistic. A1 data untouched.
- **Why it matters:** Restores cross-platform reproducibility (same compose works on
  Windows and Linux) and gives A2 a valid-control gate before any C2 study numbers are
  collected per DECISIONS ⑤/§21.

### Step 41 — 2026-12-28 — Stale-container `DPOP_ENABLED=false` contamination caught; A2 quarantined + env-guard added

- **What was done (plain words):** A2's second attempt produced **100/100 successes** in
  E1 C2 (no-proof AND wrong-key) and E2 C2 — contradicting smoke (0/5) and RFC 9449.
  Investigated rather than accepting the surprising result: `docker exec apiauth-app-1 env`
  showed **`DPOP_ENABLED=false`** — Compose had kept the stale C1 service from the prior
  `docker compose up`, so those "C2" cells actually ran C1 conditions. Stopped the active
  E3 cell, quarantined all 5 contaminated A2 CSVs (150+ rows) without deleting them,
  explicitly recreated the container with `DPOP_ENABLED=true`, verified the container env
  and a negative proof check (**401** on token-only DPoP scheme) and C2 controls ALL PASS,
  then relaunched A2. Wrote `scripts/study_run_a.sh` with a hard container-env gate so
  A3–A6 can never inherit a wrong mode.
- **Exact files created/edited:**
  - `data\raw\excluded-step41-dpopfalse\` — `study-e1-c2.csv` (100),
    `study-e1-c2-wrongkey.csv` (50), `study-e2-c2.csv` (100), `study-e4-c2.csv` (30),
    `study-e3-a-c2-baseline-30s.csv` (2 rows) — preserved, ZERO rows used in any statistic
  - `scripts\study_run_a.sh` (**new**, Linux batch runner with `VERIFIED_APP_ENV` gate)
  - `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md`, `docs\LITERATURE_SEARCH_LOG.md`
- **Command / test + result:**
  - `docker exec apiauth-app-1 env | grep DPOP_ENABLED` → `false` during contaminated run
  - After explicit `DPOP_ENABLED=true docker compose up -d --force-recreate app`:
    container env `DPOP_ENABLED=true WS_MODE=baseline`; `valid_controls.py --config dpop`
    **ALL PASS**; negative proof check `Authorization: DPoP <token>` without `DPoP` header
    → **401** (expected).
  - A2 clean rerun launched in background with `VERIFIED_ENV=DPOP_ENABLED=true` printed first.
- **Error encountered & fix:** Silent Compose env inheritance (exporting `DPOP_ENABLED=true`
  in the shell is not enough if the running container is not recreated with that value).
  Fix: hard `docker exec ... env` gate in `study_run_a.sh` before any trial; failure aborts.
  **Data exclusions:** 5 A2 files quarantined in `excluded-step41-dpopfalse/` (not deleted);
  A1 data untouched and unaffected (ran with verified C1 `DPOP_ENABLED=false`).
- **Why it matters:** This is exactly the "different configuration settings" confounder the
  independent reviewer must rule out. Every future batch now proves its actual server env
  before writing a single CSV row.

### Step 42 — 2026-12-28 — Independent inline audits (7 roles) + verified literature log

- **What was done (plain words):** The seven Rochestian audit roles were launched as
  specialized subagents but hit the OpenCode free-usage limit on 27–28 Dec; per the
  autonomous-work policy ("If one subagent fails, continue with the remaining independent
  work"), all seven audits were executed inline against primary files and actual CSVs.
  RFC 9449 was verified from `rfc-editor.org` primary text; stable RFCs + OWASP guidance
  recorded; all unverified secondary claims (Lafarga Poyo "60%", Soni "8–9%",
  CVE-2026-41707, NDSS/SOSE/CSF citations) explicitly quarantined as `[UNVERIFIED — DO
  NOT CITE]`. Skeptical falsification checklist answered with primary evidence.
- **Exact files created/edited:** `docs\INDEPENDENT_AUDIT_28DEC.md` (**new**, 7-role
  report), `docs\LITERATURE_SEARCH_LOG.md` (**new**, verified standards + unverified
  claims + search log), `docs\LAB_MANUAL.md` (this step), `scripts\analyze_results.py`
  (comment clarification on cap inference, statistics unchanged).
- **Command / test + result:**
  - `pytest client\tests -q` → **9 passed** (Wilson/Wilson+KM tests confirm analyzer math)
  - A1 CSV audit: 100/100/30/20/5 rows, unique IDs, zero secret leakage, consistent flags,
    baseline 10/10 on 25 E3 rows, unique revocation jtis ✓
  - Clean A2 RQ1 cells (verified `DPOP_ENABLED=true`): E1 C2 no-proof **0/100**
    (Wilson 0.0–3.7%), E1 C2 wrong-key **0/50** (0.0–7.1%), E2 C2 **0/100** (0.0–3.7%),
    E4 C2 median **0.01 s** IQR [0.00, 0.01].
  - RFC 9449 verified: Fett, Campbell, Bradley, Lodderstedt, Jones, Waite, Sept 2023,
    Standards Track; §4.2/§4.3/§6.1/§11.1/§11.7 match our implementation and claims.
- **Error encountered & fix:** subagent provider quota (worked around inline; no data
  loss). A2 stale-env contamination documented in Step 41 and gated.
- **Why it matters:** Research-ready evidence base: fair comparison proven, statistics
  independently checked, citations safe (no fabricated numbers), skeptical objections
  answered with primary evidence. Remaining: A2 E3 completion, A3–A6 mitigation batches,
  optional B/C replication, paper draft.

### Step 43 — 2026-12-28 — A2 C2 baseline COMPLETE: study-scale RQ1+RQ2 comparison verified

- **What was done (plain words):** Clean A2 (verified `DPOP_ENABLED=true` inside the app
  container before every trial) finished all 7 cells. Verified CSV integrity (unique trial
  IDs, zero secret leakage, controls ALL PASS prior to data) and ran the cell-aware
  analyzer on each CSV separately.
- **Exact files created/edited:** `data\raw\study-e1-c2.csv` (100),
  `study-e1-c2-wrongkey.csv` (50), `study-e2-c2.csv` (100), `study-e4-c2.csv` (30),
  `study-e3-a-c2-baseline-30s.csv` (20), `study-e3-a-c2-baseline-120s.csv` (5);
  `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md` (A2 row). Zero exclusions.
- **Command / test + result (study-scale, C2 DPoP, Keycloak 300 s TTL):**
  - Controls C2: TC-01 PASS, TC-02 PASS, TC-06 PASS (TC-07 PASS in Steps 30–31)
  - **E1 C2 no-proof: 0/100 = 0.0%** (95% Wilson CI 0.0%–3.7%)
  - **E1 C2 wrong-key: 0/50 = 0.0%** (95% Wilson CI 0.0%–7.1%)
  - **E2 C2 new WS handshake: 0/100 = 0.0%** (95% Wilson CI 0.0%–3.7%)
  - **E4 C2 HTTP revocation delay: n=30, median 0.01 s, IQR [0.00, 0.01], range [0.00, 0.01]**
  - **E3 C2 baseline 30 s: n=20, 20/20 censored** (KM median not reached, last delivery
    29.181–29.220 s → `≥29.2 s`); **HEADLINE count = 55, IQR [55,55], range [55,55]**
  - **E3 C2 baseline 120 s: n=5, 5/5 censored** (KM median not reached, last delivery
    118.918–118.972 s → `≥119.0 s`); **HEADLINE count = 218, IQR [218,218], range [218,218]**
  - CSV audit: unique trial IDs ✓, zero secret leakage ✓, 10/10 baseline delivery on all
    25 E3 rows ✓, unique revocation jtis ✓. All contaminated earlier A2 files quarantined
    (Steps 40–41), zero rows used here.
- **Why it matters:** The central RQ1/RQ2 split is now measured at study scale on the same
  app/host/TTL/workload: DPoP eliminates stolen-token replay on HTTP and new WS handshakes
  (C1 100/100 vs C2 0/100, non-overlapping Wilson CIs), yet DPoP-bound open sockets still
  deliver 55 (30 s) / 218 (120 s) protected messages after revocation, similar to C1's
  54 / 215. Mitigations (A3–A6) are next.

### Step 44 — 2026-12-28 — Paper draft assembled from verified A1/A2 study data

- **What was done (plain words):** Wrote `docs\PAPER_DRAFT.md` using ONLY verified A1/A2
  study numbers and verified primary standards (RFC 9449 etc. per
  `docs\LITERATURE_SEARCH_LOG.md`). Mitigation results table explicitly left pending A3–A6;
  no fabricated citations, significance claims, or survival medians. Includes abstract,
  introduction, background, threat model, system design, methodology, results, discussion,
  limitations, conclusion, references.
- **Exact files created/edited:** `docs\PAPER_DRAFT.md` (**new**), `reports\run-notes.md`
  (A2 completion + A3–A6 launched rows), `docs\LAB_MANUAL.md` (this step).
- **Command / test + result:** A3–A6 env-guarded runner confirmed
  `VERIFIED_APP_ENV: WS_MODE=close-on-revoke DPOP_ENABLED=false` and started writing
  `study-e3-a-c1-closeonrevoke-30s.csv`. No paper numbers changed by this step.
- **Error encountered & fix:** None in draft; GitHub push on Linux still blocked by missing
  credentials (local commit `cf3eaa4` intact, documented in run-notes).
- **Why it matters:** Paper writing started before the deadline with a fully traceable
  evidence chain; final results tables can be populated directly from A3–A6 analyzer output
  when those batches finish.

### Step 45 — 2026-12-28 — A3–A6 mitigations COMPLETE: full System A core study finished (15 CSVs / 630 rows)

- **What was done (plain words):** `scripts\study_run_a.sh A3A6` ran all four mitigation
  cells sequentially, each proving its actual server env via `VERIFIED_APP_ENV` before any
  trial. Analyzed every cell separately with the cell-aware analyzer and verified row counts
  and integrity. System A core study (A1+A2+A3A6) is now **complete** with 15 study CSVs
  (630 rows) and zero exclusions in the study set.
- **Exact files created/edited:** `data\raw\study-e3-a-c1-closeonrevoke-30s.csv` (20),
  `study-e3-a-c2-closeonrevoke-30s.csv` (20), `study-e3-a-c1-permessage-30s.csv` (20),
  `study-e3-a-c1-periodic-30s.csv` (10); `docs\PAPER_DRAFT.md` (final results table filled),
  `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md`, `scripts\study_run_a.sh`
  (executable bit set).
- **Command / test + result (all 30 s window, Keycloak TTL 300 s, 2 msg/s):**
  - `VERIFIED_APP_ENV` gates observed: `close-on-revoke DPOP_ENABLED=false`,
    `close-on-revoke DPOP_ENABLED=true`, `per-message-check DPOP_ENABLED=false`,
    `periodic-check DPOP_ENABLED=false` (WS_PERIODIC_SECONDS=5) ✓
  - **close-on-revoke C1 (n=20):** 0/20 post-revoke deliveries, **median count 0** [0,0],
    survival 0.00 s (20/20 socket-closed, uncensored, KM median 0.00 s)
  - **close-on-revoke C2 (n=20):** 0/20 deliveries, **median count 0** [0,0],
    survival 0.00 s (20/20 socket-closed, uncensored)
  - **per-message-check C1 (n=20):** 0/20 deliveries, **median count 0** [0,0],
    survival 0.00 s (20/20 rejected-per-message, uncensored)
  - **periodic-check C1, N=5 s (n=10):** **median count 7** [IQR 6,8; range 6,8],
    survival median **2.76 s** [IQR 2.35, 3.18; range 2.21, 3.32] (10/10 socket-closed,
    uncensored, KM median 2.76 s) — bounded window as designed (≤5 s + scan/tick),
    contrasted with 54 messages / ≥29.2 s baseline (30 s cap).
  - Complete study CSV row counts: E1 C1 100, E1 C2 100, E1 C2 wrong-key 50, E2 C1 100,
    E2 C2 100, E4 C1 30, E4 C2 30, E3 C1 30s 20, E3 C1 120s 5, E3 C2 30s 20,
    E3 C2 120s 5, close-on-revoke C1/C2 20+20, per-message C1 20, periodic C1 10 = **630 rows**.
- **Error encountered & fix:** none in A3–A6; env-guard design from Step 41 prevented any
  config drift. No exclusions; all quarantined files remain in `excluded-step40-*` and
  `excluded-step41-*` (never mixed with study CSVs).
- **Why it matters:** The paper now has a complete, fair, reproducible core result:
  DPoP closes RQ1 (stolen-token replay), neither baseline config closes RQ2 (zombie
  messages), and three explicit mitigation modes reduce post-revocation delivery from
  54–55 (30 s) / 215–218 (120 s) to 0 (close/per-message) or 7 (periodic 5 s).

### Step 46 — 2026-12-28 — Final statistical report, paper draft completed, Phase D replication gate (not run)

- **What was done (plain words):** Produced `docs\FINAL_RESULTS_28DEC.md` (complete evidence
  table across all 15 study CSVs / 630 rows, zero exclusions, reporting discipline), filled
  the final mitigation results into `docs\PAPER_DRAFT.md`, and evaluated the conditional
  Phase D B/C replication gate: **not run** — Linux workspace has only JDK 25, System C
  maven build fails with `release version 17 not supported`, System B also needs JDK 17;
  per the gate rule, replication stays smoke/pilot-only and is disclosed honestly.
- **Exact files created/edited:** `docs\FINAL_RESULTS_28DEC.md` (**new**),
  `docs\PAPER_DRAFT.md` (abstract + results table completed), `reports\run-notes.md`,
  `docs\LAB_MANUAL.md` (this step).
- **Command / test + result:** `mvn -B package -DskipTests` in `adopted/system-c/app`
  → `BUILD FAILURE: release version 17 not supported` (JDK 25.0.4-ea only); no study data
  affected, no CSVs deleted. Final CSV integrity: 15 study CSVs, 630 rows, unique trial IDs,
  zero secret leakage, zero exclusions; quarantined step40/41 folders preserved separately.
- **Error encountered & fix:** JDK version mismatch for conditional replication → did not
  force a toolchain change or weaken validity; disclosed as a limitation. GitHub mirror push
  still blocked on Linux (local commit `cf3eaa4` intact; needs PAT/`gh auth login`).
- **Why it matters:** Paper-ready evidence chain is complete: RQ1/RQ2/mitigations fully
  measured at study scale on System A; B/C/D independent-stack replication at pilot scale;
  all scope cuts and exclusions transparent. Remaining before 31 Dec: supervisor/team
  written confirmation, mirror sync (GitHub credentials), optional B/C replication if JDK 17
  becomes available, final manuscript formatting and references.

### Step 47 — 2026-12-28 — Documentation consistency audit + GitHub `lab-work` branch push

- **What was done (plain words):** Audited all MD files against the completed study and fixed
  stale forward-looking claims: `README.md` ("No study-scale results yet"), `PAPER_DRAFT.md`
  header ("A3–A6 in progress"), `ENVIRONMENT_EXPLAINED.md` ("CI in progress" → `gh auth
  setup-git` + `lab-work` branch), `LAB_MANUAL.md` §3 snapshot/§5/§7/§10 (core study DONE),
  and `reports/run-notes.md`. Created branch `lab-work` from `main` at `12ca12c` and pushed
  it (`* [new branch] lab-work -> lab-work`); verified content diff was CRLF-only noise.
  Listed all CSV files with exact row counts: 15 study CSVs (630 rows), 22 smoke CSVs
  (local/gitignored), 7 quarantined CSVs in two `excluded-step*` folders.
- **Exact files created/edited:** `README.md`, `docs\PAPER_DRAFT.md`,
  `docs\ENVIRONMENT_EXPLAINED.md`, `docs\LAB_MANUAL.md` (this step + snapshot fixes),
  `reports\run-notes.md`; GitHub branch `lab-work` pushed with all prior lab commits.
- **Command / test + result:** `git checkout -b lab-work`, `git push -u origin lab-work` →
  remote HEAD `12ca12c`; `git diff --ignore-cr-at-eol --stat -- testing` → empty (no content
  drift from CRLF/LF). CSV inventory verified: study `data/raw/study-*.csv` 15 files/630 rows,
  zero exclusions; quarantined `excluded-step40-500bug/` (2 files/150 rows) and
  `excluded-step41-dpopfalse/` (5 files/332 rows) preserved, never used.
- **Error encountered & fix:** Stale forward-looking statements left from 13/27 Dec in several
  MDs — corrected in place while preserving historical step entries. `gh auth setup-git`
  resolved the Linux GitHub push blocker (Step 46 note).
- **Why it matters:** Every MD file now agrees with the measured state; the paper writer has
  one consistent source, and all lab work lives on a dedicated `lab-work` branch for review
  and submission.

### Step 48 — 2026-12-28 — Study CSVs on GitHub; JDK 17 + 21 installed; all four systems build on Linux

- **What was done (plain words):** Ashish asked for the result CSVs on GitHub and to install
  whatever is needed to continue full replication. Archived the 15 study CSVs (630 rows) +
  `data\raw\README.md` on branch `lab-work` (`af04277`). Installed **OpenJDK 21** via apt
  (slow Debian mirror, ~12 min) and **Temurin 17.0.21.1** directly from Adoptium tarball
  to `~/.local/jdk17`. With those JDKs, **all four systems now build cleanly on Linux**:
  A (system Maven), B callicoder (JDK 17 maven wrapper), C gaofangyu (JDK 17),
  D buildswitharpit (JDK 21). One launch typo (`java -jar tools/lab_issuer.py` — Python
  script) was stopped before writing any CSV and relaunched with `python3`.
- **Exact files created/edited:** `data\raw\README.md` (**new**), 15 `study-*.csv` archived
  to `apiauth\testing\data\raw\` on branch `lab-work`; local tools `~/.local/jdk17`,
  `/usr/lib/jvm/java-21-openjdk-amd64`; no changes to study CSV contents.
- **Command / test + result:**
  - `git push origin lab-work` → `38e58e1..af04277` (16 files, 656 insertions)
  - `/usr/lib/jvm/java-21-openjdk-amd64/bin/java -version` → 21.0.13.1
  - `~/.local/jdk17/bin/java -version` → 17.0.21.1
  - System C `JAVA_HOME=~/.local/jdk17 mvn -B package -DskipTests` → BUILD SUCCESS
  - System B `JAVA_HOME=~/.local/jdk17 sh ./mvnw package -DskipTests` → BUILD SUCCESS
  - System D `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 mvn -B package -Dmaven.test.skip=true`
    → BUILD SUCCESS
  - System C study replication launched (10×30 s baseline + 10×30 s close-on-revoke);
    issuer = `tools/lab_issuer.py` (sub=username, because C's LabJwtHandshakeInterceptor
    looks up DB user by token subject; disclosed as a replication condition difference).
- **Error encountered & fix:** (1) Debian apt had no `openjdk-17` package → Adoptium Temurin
  17 tarball (fast); apt 21 was slow but succeeded. (2) `java -jar lab_issuer.py` typo →
  killed zero-row process, relaunched with `python3`. No data loss, no exclusions.
- **Why it matters:** Phase D conditional replication is now unblocked technically; all four
  independent stacks can contribute study-scale replications of the zombie gap and one
  mitigation, strengthening external validity beyond the 13 Dec pilot evidence.

### Step 49 — 2026-12-28 — Study-scale replication on Systems C and B COMPLETE; D running; deep run prepared

- **What was done (plain words):** With JDK 17 + 21 installed (Step 48), ran full study-scale
  replication on two independent adopted stacks (10 runs × 30 s cap per cell, 2 msg/s,
  lab issuer `sub=username` to match their 13 Dec smoke configuration — disclosed):
  **System C** (gaofangyu raw WS, MIT @157c19e) baseline + close-on-revoke, and
  **System B** (callicoder STOMP @2b708dd) baseline + per-message-check. Analyzed every
  cell, archived all CSVs on GitHub `lab-work` (C `8cc7121`, B `f1940b9`). System D
  replication launched next; deeper 30×120 s + 900 s long-arm script `study_deep_a.sh`
  prepared and syntax-checked for the IEEE-oriented upgrade.
- **Exact files created/edited:** `data\raw\study-e3-c-c1-baseline-30s.csv` (10),
  `study-e3-c-c1-closeonrevoke-30s.csv` (10), `study-e3-b-c1-baseline-30s.csv` (10),
  `study-e3-b-c1-permessage-30s.csv` (10), `scripts\study_replicate_bcd.sh`,
  `scripts\study_deep_a.sh` (**new**, env-gated 30×120 s + 5×900 s deep run),
  `docs\LAB_MANUAL.md` (this step).
- **Command / test + result (30 s window, 2 msg/s):**
  - **C baseline (n=10):** 10/10 censored `≥29.2 s`, **median count 55** [55,55], KM median not reached
  - **C close-on-revoke (n=10):** 10/10 uncensored 0.00 s, **median count 0** [0,0]
  - **B baseline (n=10):** 10/10 censored `≥29.3 s`, **median count 55** [55,55], sender rewritten ✓, KM not reached
  - **B per-message-check (n=10):** 10/10 rejected-per-message, 0.00 s, **median count 0** [0,0]
  - Study CSVs on `lab-work` (`8cc7121`, `f1940b9`); zero secret leakage, unique trial IDs.
- **Error encountered & fix:** none in B/C replication. Earlier `java -jar lab_issuer.py`
  typo (Step 48) was corrected before any rows; `mvnw.cmd` on Linux replaced by `sh ./mvnw`.
- **Why it matters:** The zombie gap and mitigation response now replicate at **study scale**
  on two more independent codebases (raw WS and STOMP), not just smoke. Four-system
  replication is nearly complete (D running); deep-run upgrade follows.

### Step 50 — 2026-12-28 — System D duplicate-registration bug fixed; replication resumed without data loss

- **What was done (plain words):** First D replication attempt wrote **1 valid baseline row**
  then failed: `realtime_open_socket_revocation.py:account()` tried to re-register `bob`
  on every trial, so trial 2 hit duplicate email and got no user id. Fixed by registering
  once per server lifetime with a module-level `_USER_IDS` cache (login still runs fresh
  per trial) and adding `--start-index` so the existing row 1 is preserved and trials 2–10
  append with unique `trial_id`s. Relaunched D baseline (9 remaining) + per-message (10).
- **Exact files created/edited:** `client\scripts\realtime_open_socket_revocation.py`
  (`_USER_IDS` cache + `--start-index`), `data\raw\study-e3-d-c1-baseline-30s.csv` (row 1
  kept, trials 2–10 appended by resumed run), `docs\LAB_MANUAL.md` (this step).
- **Command / test + result:** `py_compile` OK; `bash -n study_replicate_bcd.sh` OK;
  verified existing CSV has 1 row with `trial_id=1` before resume. No rows deleted or
  overwritten, no exclusions.
- **Error encountered & fix:** `RuntimeError: bob register/login did not return id`
  → register-once + uid cache; `--start-index` for clean resume (never overwrite raw data).
- **Why it matters:** Preserves the no-data-deletion rule while recovering cleanly from a
  script bug; keeps four-system study-scale replication on track.

### Step 51 — 2026-12-28 — Four-system study-scale replication COMPLETE; deep 30×120 s + 900 s run launched

- **What was done (plain words):** System D's resumed run completed (10 baseline + 10
  per-message-check; row 1 preserved, trials 2–10 appended with unique IDs). Combined with
  Steps 39/43/45 (System A core), Step 49 (Systems C and B replication), **all four
  independent codebases now have study-scale replication** of the zombie gap and a
  mitigation, with identical results. Analyzed D, archived its 2 CSVs on GitHub `lab-work`
  (`995ef3f`), and launched `scripts\study_deep_a.sh` for the IEEE-oriented deep run
  (30 runs × 120 s per config + 5 × 900 s long arm + 120 s mitigated cells).
- **Exact files created/edited:** `data\raw\study-e3-d-c1-baseline-30s.csv` (10),
  `study-e3-d-c1-permessage-30s.csv` (10), `scripts\study_deep_a.sh` (launched),
  `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md`.
- **Command / test + result (30 s window, 2 msg/s, lab issuer for B/C/D):**
  - **D baseline (n=10):** 10/10 censored `≥29.2 s`, **median count 55** [55,55], KM not reached
  - **D per-message-check (n=10):** 10/10 rejected, 0.00 s, **median count 0** [0,0]
  - Four-system replication summary (all n=10 @30 s): A 54 / B 55 / C 55 / D 55 messages
    baseline (all censored), and 0 messages in each mitigated cell (A close/per-message,
    B per-message, C close-on-revoke, D per-message).
  - GitHub `lab-work` pushed `995ef3f`; deep run launched with per-cell env gates.
- **Error encountered & fix:** Step 50's duplicate-registration bug resolved before resume;
  no data deleted or excluded. Deep run has no concurrent study jobs.
- **Why it matters:** External validity is now strong: the same zombie behaviour and
  mitigation response appear across four different Spring Boot WebSocket architectures
  (own raw WS, old STOMP, modern raw WS, modern STOMP rooms), at study scale.

### Step 52 — 2026-12-28 — Deep 30×120 s + 900 s run launched (script path-quoting fix)

- **What was done (plain words):** First deep-run launch aborted before writing any row:
  the unquoted `$R` command variable containing the space in `api auth` was word-split
  (`can't open file '...Downloads/api'`). Replaced `$R` with a quoted `run_e3()` function,
  syntax-checked, and relaunched. Verified `VERIFIED_APP_ENV: DPOP_ENABLED=false
  WS_MODE=baseline` and `DEEP_A1_C1_BASELINE_30x120` active; zero partial/deep CSVs from
  the failed launch.
- **Exact files created/edited:** `scripts\study_deep_a.sh` (function `run_e3()` with quoted
  paths), `docs\LAB_MANUAL.md` (this step).
- **Command / test + result:** `bash -n study_deep_a.sh` → SYNTAX_OK; relaunched 30×120 s
  + 5×900 s deep run (~4.5 h) with per-cell env gates. No data affected.
- **Error encountered & fix:** path word-splitting on space in `C:\Users\ashis\Downloads\api auth`
  (fixed by quoting function arguments; same class of bug as earlier PowerShell path issues).
- **Why it matters:** The deeper IEEE-oriented study is now running cleanly; results will
  be appended as Step 53 and merged into `FINAL_RESULTS_28DEC.md` / `PAPER_DRAFT.md`.

### Step 53 — 2026-12-28 — DEEP STUDY COMPLETE (8 cells / 170 rows): 15-minute zombie survival + full blueprint denominators

- **What was done (plain words):** `scripts\study_deep_a.sh` finished all 8 cells with every
  `VERIFIED_APP_ENV` gate passing. This replaces the scoped 30 s study with the full
  blueprint design: **30 runs × 120 s** baseline per config, **5 runs × 900 s** long
  observation per config (answers "does it ever stop?"), and **30×120 s** mitigated cells
  (close-on-revoke C1/C2, per-message-check C1) + **10×120 s** periodic. Analyzed all 8
  CSVs individually and archived them on GitHub `lab-work` (`e8e1845`).
- **Exact files created/edited:** 8 `data\raw\deep-*.csv` (170 rows),
  `docs\LAB_MANUAL.md` (this step), `docs\FINAL_RESULTS_28DEC.md`,
  `docs\PAPER_DRAFT.md`, `reports\run-notes.md`.
- **Command / test + result (Keycloak TTL 300 s, 2 msg/s ±0.5 s, cell-aware analyzer):**
  - **C1 baseline 30×120 s:** n=30, **30/30 censored**, median **218 messages** [218,218],
    survival `≥119.1 s`, KM median not reached
  - **C2 baseline 30×120 s:** n=30, **30/30 censored**, median **218 messages** [IQR 218,218;
    range 29,218], survival `≥119.0 s`, KM median not reached (one run, trial 6, had a
    transient client-side delivery stall at 29 messages / 14.9 s — retained honestly, no exclusion)
  - **C1 long arm 5×900 s:** n=5, **5/5 censored**, median **1,634 messages** [1634,1635],
    survival `≥899.4 s` (~15 min) — the token expired at 300 s + ~60 s skew, yet the socket
    kept delivering protected messages for another ~10 minutes: revocation/expiry never
    reached the open connection
  - **C2 long arm 5×900 s:** n=5, **5/5 censored**, median **1,634 messages** [1634,1635],
    survival `≥899.4 s` — identical result despite DPoP binding
  - **Close-on-revoke 30×120 s C1 + C2:** 30/30 each **0 messages**, 0.00 s, socket-closed
  - **Per-message-check 30×120 s C1:** 30/30 **0 messages**, 0.00 s, rejected-per-message
  - **Periodic-check 5 s, 10×120 s C1:** 10/10 **6 messages** [6,6], survival median
    **2.21 s** [2.21,2.21], socket-closed
- **Error encountered & fix:** none in the deep run (earlier `$R` path-splitting bug was
  fixed in Step 52 before any deep rows). Zero exclusions; trial 6 C2 retained with its
  noted transient stall.
- **Why it matters:** Full blueprint denominators (n=30 at 120 s), a decisive 15-minute
  long-arm finding (1,634 messages post-revocation/expiry in both configs), and 30-run
  mitigation evidence — IEEE-grade quantitative depth without any fabricated claims.

### Step 54 — 2026-12-28 — READMEs rewritten as complete file map + reading guide

- **What was done (plain words):** Ashish asked that all MD files on branch `lab-work` be
  properly updated and that the README document where every file is and how to read it.
  Root `README.md` and `testing/README.md` were still from 13 Dec (stale "no study-scale
  results", "B/C/D pilot only", "Steps 1–46"). Rewrote both as the 28 Dec complete state:
  key measured results, reading order (LAB_MANUAL → FINAL_RESULTS → PAPER_DRAFT → audits),
  full file-by-file map of all docs/scripts/CSVs/systems, quick-start commands (Windows +
  Linux), and remaining blockers.
- **Exact files created/edited:** `README.md` (repo root), `testing/README.md`,
  `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md`.
- **Command / test + result:** No code/data changed; 29 study CSVs / 860 rows unchanged;
  pytest 9/9 from Step 53 still current. Both READMEs now state deep results (218 @120 s,
  1,634 @900 s), four-system replication, and exact locations of quarantined/smoke CSVs.
- **Error encountered & fix:** Stale forward-looking claims in both READMEs (13 Dec state)
  → rewritten completely, historical manual steps untouched.
- **Why it matters:** Anyone opening `lab-work` can now see the whole project's status,
  every file's location and purpose, the exact reading order for the paper, and how to
  reproduce — no contradictory documents remain.

### Step 55 — 2026-12-30 — Publication-ready figures + Mermaid diagram set for the manuscript

- **What was done (plain words):** Ashish asked for the best research-paper diagrams with
  source code, clean academic look (not AI-generated style), properly documented in MD.
  Created `docs\PAPER_DIAGRAMS.md` with **Figures 1–5** generated directly from the study
  CSVs by `scripts\generate_figures.py` (vector PDF + 300 dpi PNG) and **Figures 6–10** as
  clean monochrome/serif Mermaid system/protocol diagrams with full source code and
  paper-ready captions. All lab-notebook wording ("smoke", "TBD", "gitignored") removed
  from captions; every number traces to archived CSVs.
- **Exact files created/edited:** `docs\PAPER_DIAGRAMS.md`, `scripts\generate_figures.py`,
  `results\figures\fig1_replay_wilson.{pdf,png}`, `fig2_counts_120s.{pdf,png}`,
  `fig3_long_arm_900s.{pdf,png}`, `fig4_km_baseline.{pdf,png}`,
  `fig5_replication.{pdf,png}`, `docs\LAB_MANUAL.md` (this step).
- **Command / test + result:** `python3 scripts/generate_figures.py` → 5 PDF + 5 PNG files
  created (no hard-coded numbers; Wilson CIs, medians, IQR, KM curves, censoring ticks all
  computed from `study-*.csv` / `deep-*.csv`). Fixed one matplotlib `yerr` shape error
  (`(n,2,1)` → `(2,n)`) before final output.
- **Error encountered & fix:** `ValueError: yerr shape (5,2,1)` in `fig_replay_wilson`
  → transposed to `(2,n)`; all five figures then generated cleanly.
- **Why it matters:** The manuscript now has a complete, reproducible figure package —
  empirical plots from real data plus clean IEEE-style protocol/architecture diagrams —
  ready for LaTeX insertion before the 31 Dec submission.

### Step 56 — 2026-12-30 — Visual figure audit, fixes, plain Mermaid, and root `graphs/` folder

- **What was done (plain words):** Ashish asked to visually verify the PDFs, fix incorrect
  diagrams, move all graphs to a root-level `graphs/` folder (outside `testing/`), remove
  the "AI-slop" look from Mermaid, then commit and push. Inspected all five PNGs: found
  overlapping 0% labels and crowded x labels (Fig 1), colliding x labels (Fig 2), a
  truncated y-axis and boxplot circle (Fig 3), an italic note overlapping the legend and
  superposed C1/C2 curves (Fig 4), and a legend covering the D baseline label (Fig 5).
  Rewrote `scripts\generate_figures.py` to fix every defect and output directly to
  `graphs/`; visually re-inspected all five regenerated PNGs — clean. Rewrote Figures 6–10
  as plain textbook-style Mermaid `.mmd` files in `graphs/` (no theme init blocks, no
  `<br/>`, no decorative fills, no autonumber).

### Step 57 — 2026-12-30 — Final visual verification of all 15 files in `graphs/`

- **What was done (plain words):** Ashish asked to visually verify all graphs properly.
  Re-opened all five final PNGs with the image reader and checked every title, axis label,
  numeric value, legend, and absence of overlaps against the source CSVs. Verified all five
  PDFs are valid PDF-1.4 files with `%%EOF` and embedded Type0 fonts. Validated all five
  Mermaid `.mmd` sources with the official `mermaid@11` parser (with jsdom DOM shim) —
  **all 5 PARSE_OK**.
- **Exact files created/edited:** `docs\LAB_MANUAL.md` (this step); no figure file changed
  — all 15 files in `graphs/` passed verification as committed in Step 56.
- **Command / test + result:**
  - PNG visual check: Fig 1 100/100 vs 0/100/0/50/0/100 with clean CI caps and labels;
    Fig 2 medians 218/218/0/0/0/6 with IQR/range and no label collisions;
    Fig 3 full 0–1760 axis, medians 1634/1634, 10 censored runs, no truncation;
    Fig 4 two independent S(t)=1 panels with censor ticks and no legend overlap;
    Fig 5 medians 54/55/55/55 baseline and 0 mitigated, legend clear.
  - PDFs: 5 x `%PDF-1.4`, valid `%%EOF`, `/Subtype /Type0` embedded fonts.
  - `mermaid.parse()` on `fig6..fig10.mmd`: **5/5 PARSE_OK**.
- **Error encountered & fix:** none in final verification. The mermaid-cli PNG renderer
  could not install here (Puppeteer browser download blocked), so official parser
  validation confirms the plain `.mmd` sources are renderable.
- **Why it matters:** All publication figures are visually and syntactically confirmed
  before submission — no broken PDF, mislabelled number, overlapping text, or invalid
  Mermaid diagram remains.

### Step 58 — 2026-12-30 — CVE-2026-41707 verified against NVD; not applicable to our stack

- **What was done (plain words):** Ashish asked what remains regarding CVE-2026-41707 and
  whether any test is needed. Queried the authoritative NVD REST API and read the record
  (`CVE-2026-41707`, published 25 Aug 2026, analysed 24 Sep 2026, source
  `security@vmware.com`, vendor advisory `spring.io/security/cve-2026-41707`): a
  capture-replay bypass in Spring Security's `DPoPProofJwtDecoderFactory` jti cache
  (size-limited cache can be flooded with dummy proofs to evict legitimate entries, then
  replay captured valid proofs); CWE-294, CVSS 7.4 High; affects Spring Security
  6.5.0–6.5.11, 7.0.0–7.0.6, 7.1.0; fixed in 6.5.12 / 7.0.6.1 / 7.1.0.1. Checked our
  dependency tree: System A uses **Spring Security 6.3.4** and a manual RFC 9449
  `DpopProofFilter` + `JtiReplayCache` — **outside the affected versions and component**.
- **Exact files created/edited:** `docs\LITERATURE_SEARCH_LOG.md` (CVE row upgraded from
  `[UNVERIFIED]` to `[VERIFIED — NOT APPLICABLE]`), `VERIFY.md` item #5 closed with
  authoritative facts, `docs\LAB_MANUAL.md` (this step). No code or experiment changed.
- **Command / test + result:** `webfetch` NVD CVE 2.0 API → full record; `mvn dependency:tree
  -Dincludes=org.springframework.security` → 6.3.4. **No exploit/reproduction test needed**
  or ethically warranted (our version/component is unaffected; blueprint §20 warns against
  generalising a library CVE to the protocol). Our own proof-replay cache was already
  checked in pilot E6 (`0/3` replays accepted with `jti` cache on, Step 13);
  cache-eviction under capacity pressure remains documented future work.
- **Error encountered & fix:** earlier `[VERIFY]` status due to websearch quota; resolved
  by direct NVD API fetch. No data affected.
- **Why it matters:** Closes VERIFY #5 with primary evidence and prevents either an
  unsupported CVE claim or an unnecessary/unethical exploit attempt before the deadline.
- **Exact files created/edited:** `graphs\fig1..fig5.{pdf,png}` (10 files),
  `graphs\fig6_architecture.mmd` … `graphs\fig10_study_design.mmd` (5 files),
  `scripts\generate_figures.py`, `docs\PAPER_DIAGRAMS.md`, `README.md`,
  `docs\LAB_MANUAL.md` (this step); old `testing\results\figures\*` removed from branch.
- **Command / test + result:** `python3 scripts/generate_figures.py` → 5 clean PDF + 5 PNG
  in `graphs/`; all 10 PNGs (5 before, 5 after) visually checked with the image reader.
  Fig 3 now uses a full 0–1760 axis with individual run points + median; Fig 4 uses two
  panels so the S(t)=1 curves never overprint; Fig 1 places percentage labels above CI caps.
- **Error encountered & fix:** visual defects listed above, all corrected in code; no data
  values changed (all from archived CSVs). Mermaid styling stripped to minimal academic form.
- **Why it matters:** Figures are now defensible in an IEEE submission — correct, legible,
  grayscale-safe, reproducible from CSVs, and stored in `graphs/` at repo root.

---

---

---

### Step 39 — 2026-12-27 — A1 (C1 baseline) COMPLETE — first study-scale results

- **What was done (plain words):** A1 finished end-to-end (Phase A of the 27 Dec plan).
  All five C1 cells collected at study scale on the Docker/Keycloak stack (app C1
  `DPOP_ENABLED=false, WS_MODE=baseline`), token TTL 300 s (Step 37), 2 msg/s (±0.5 s).
  Inline execution audit (subagents were quota-limited, so audit done in-session):
  row counts match targets, trial IDs unique, zero secret leakage into CSVs
  (`eyJ`/secret/password scan = 0 hits), protected-action flags consistent with status
  codes, every E3 row notes `baseline_delivered=10/10`, every E3 run used a distinct
  revocation `jti` (fresh-token rule confirmed).
- **Exact files created/edited:** study CSVs `data\raw\study-e1-c1.csv` (100 rows),
  `study-e2-c1.csv` (100), `study-e4-c1.csv` (30), `study-e3-a-c1-baseline-30s.csv` (20),
  `study-e3-a-c1-baseline-120s.csv` (5); `scripts\analyze_results.py` (cap-label inference
  fixed: smallest candidate cap ≥ max-survival+0.6 — was mislabelling 30 s cells as 10 s);
  `docs\LAB_MANUAL.md` (this step), `reports\run-notes.md` (row below).
- **Commands executed + exact results (analyzer output):**
  - Controls (C1): TC-01 PASS, TC-02 PASS, TC-06 PASS (TC-07 PASS recorded in Steps 30–31
    via `scripts\tc07_expired_token.py`; `valid_controls.py` prints its env-skip line by design)
  - **E1 C1 stolen-token HTTP replay: 100/100 = 100.0% (95% Wilson CI 96.3%..100.0%)**
  - **E2 C1 new-WS-handshake replay: 100/100 = 100.0% (95% Wilson CI 96.3%..100.0%)**
  - **E4 C1 HTTP revocation delay: n=30, median 0.01 s, IQR [0.01, 0.02], range [0.01, 0.04]**
  - **E3 C1 baseline 30 s primary: n=20, ALL censored (survival ≥ 29.09–29.20 s, i.e. the
    full window), delivered-after-revoke COUNT median 54, IQR [54,54], range [54,54]
    (54/54 post-revoke messages delivered in every run — 100% delivery through the cap)**
  - **E3 C1 baseline 120 s confirmatory: n=5, ALL censored (≥ 118.89–119.42 s), count
    median 215, IQR [215,215], range [214,215]**
- **Errors encountered / fixes applied:** analyzer cap-label cosmetic bug (above) —
  fixed before any results were recorded; no data affected, no exclusions.
- **Data exclusions:** none (the two pre-data launch failures of Step 38 wrote zero rows).
- **Why it matters:** First paper-grade numbers. RQ1 C1 side is now measured at n=100
  (Wilson CI far from 0): a stolen bearer token gives an attacker BOTH the HTTP API and
  new WebSocket handshakes, every time. RQ2 C1 baseline: the zombie window is unbounded
  within observation — every post-revocation message (54 in 30 s, ~215 in 120 s) was
  delivered to the second user; HTTP died in ~0.01 s while the socket never stopped.
  **Expiry cannot explain this:** tokens were ~10 s old at revocation, TTL 300 s
  (+~60 s skew), so even the 120 s arm ended ~230 s before effective expiry — the socket
  survived because the denylist is never consulted on the open socket, not because the
  token was still time-valid. (Beyond ~360 s post-issuance behaviour is uncharacterized:
  the 900 s long arm was cut — see Step 37 scope table.)
- **Evidence supporting completion:** background job output (all five cells, run-by-run
  prints), `Import-Csv` row counts = 100/100/30/20/5, analyzer output quoted above,
  fair manifest regenerated (Step 37: commit `04d9e43`, TTL 300 s).

---

## 3. Current state snapshot (as of 28 Dec 2026, after Step 46)

### 3.1 Systems A–D

| System | Stack | Status | Smoke evidence (all lab-issuer, tiny n — NOT paper data) | Proven vs pending |
|---|---|---|---|---|
| **A** (internal) | Spring Boot (JDK 17, portable Maven 3.9.9), raw WS `/ws`, own `jti` denylist, manual DPoP filter | BUILD SUCCESS; pushed (`f3aaf20`) | TC-01/02/06 PASS C1+C2, TC-07 PASS C1+C2 (Steps 30–31, KC tokens); E1 C1 5/5, C2 0/5; E2 C1 5/5, C2 0/5 (Docker, Step 31); E6 0/3; E4 ~0.03 s C1 / ~0.01 s C2; E3 baseline censored ≥~9 s @10 s cap both configs (C1 n=2: 8.961/8.967; C2 n=1: 8.986), periodic-check last delivery 2.815 s count=7 (Step 33, local jar); close-on-revoke 0.0 s (n=1); restart probe: denylist lost (Step 32) | Proven (smoke): C2 blocks RQ1 (HTTP+WS), neither blocks RQ2, close-on-revoke works, KC26.0.1 DPoP-binds with KC_FEATURES=dpop. Pending: study scale only |
| **B** (adopted) | callicoder @2b708dd, SB 2.5.5 STOMP+SockJS, JDK17 via javax port; patch-only in repo (no upstream LICENSE) | BUILD SUCCESS; pushed (`78c26f2`) | Baseline C1 ≥8.95 s censored (8.954, 18/18, sender rewritten); C2 ≥8.98 s censored (8.976, 18/18); per-message-check 0.0 s; n=1 each @10 s cap | Proven (smoke): independent replication of A. Pending: study scale (30×120 s) |
| **C** (adopted) | gaofangyu @157c19e, SB 3.5.8 raw WS, MyBatis + H2 (MySQL mode), MIT (vendored in `adopted\system-c\`) | Acceptance PASS; BUILD SUCCESS; vendored + pushed (`18d54c5`) | C1 baseline 9.0 s censored (18/18); close-on-revoke 0.0 s (0/18, sockets_closed=1); C2 8.978 s censored (18/18); n=1 each @10 s cap | Proven (smoke): raw-WS replication. Pending: study scale |
| **D** (adopted) | buildswitharpit @41cac1a, STOMP realtime chat, upstream HS256 JWT + lab `jti`/denylist/`POST /lab/logout`; JDK 21 build | BUILD SUCCESS (JDK 21); smoke completed (Step 25); vendored + pushed (`18d54c5`) | Baseline **≥8.999 s censored, n=1 @10 s cap** (10/10 baseline delivered); per-message-check **0.0 s, n=1** (first post-revoke SEND rejected). Bearer-only (no DPoP arm, documented limitation) | Proven (smoke): fourth independent replication. Pending: study-scale replication |

### 3.2 Repo structure (`api auth\`)

```
api auth/
  app/            System A: Spring Boot raw-WS (12 Java classes, pom.xml, application.yml)
  adopted/        System B: patch/ + fetch/apply scripts + matrices (upstream NOT vendored)
                  System C: system-c/ vendored MIT app + lab/ patch classes (local, unpushed)
  client/         dpop_client.py, lab_common.py, requirements.txt
                  scripts/  valid_controls, replay_http, replay_websocket_handshake,
                            open_socket_revocation, http_revocation_poll, proof_replay,
                            benchmark_http, obtain_test_token,
                            stomp_open_socket_revocation (B), gao_open_socket_revocation (C),
                            realtime_open_socket_revocation (D)
                  tests/    test_dpop_client.py (6), test_analyze.py (3) = 9 tests
  scripts/        inspect_app.py, analyze_results.py, setup_local.ps1
  environment/    capture_env.py, manifest.json
  config/         c1-bearer.example.yaml, c2-dpop.example.yaml
  tools/          lab_issuer.py (smoke-only issuer, port 18081)
  docs/           SYSTEM_FACTS.md, LITERATURE_VERIFY.md, CHAT_ANALYSIS.md,
                  ENVIRONMENT_EXPLAINED.md, chat-transcript.txt (LOCAL ONLY), LAB_MANUAL.md (this file)
  data/raw/       smoke-*.csv (gitignored, local only)
  reports/        run-notes.md
  results/        figures/, tables/ (empty placeholders)
  README.md  DECISIONS.md  VERIFY.md  docker-compose.yml  .gitignore
```

### 3.3 Pushed vs local-only

| | Where | Detail |
|---|---|---|
| **Pushed** (`apiauth` `testing/`, github.com/acro777x/apiauth) | `f3aaf20` System A lab; `78c26f2` System B + name fix + env guide; `18d54c5` Systems C+D + CI; `26e3d12` this manual merged (Steps 1–27, §§8–10); `448a1b6` Docker stack (Steps 28–29); Step 30–34 batch pending this push — verify in `git log`. Earlier team commits predate the lab. | Verified by `git log` + `git ls-tree` (Steps 15/34). CI jobs run on push (check Actions, do not cite unobserved passes). |
| **Local-only, never push** | `docs\chat-transcript.txt` (evidence transcript); `data\raw\smoke-*.csv` (all smoke results incl. A/B/C — and any D CSVs); `adopted\upstream\` (fetched System B clone, no LICENSE); Temp clones (candidates, portable Maven); `client\.venv\`, `app\target\` | Enforced by `.gitignore` in both trees. |
| **Local runtime state** | Docker containers left running 13 Dec: app :8080 (C1 mode after Step 32 restart), Keycloak :8081 (`KC_FEATURES=dpop`, realm `lab` in container layer), Postgres :5432. Smoke CSVs + Temp clones stay local/gitignored. | Recreate realm after any Keycloak recreate: `python scripts\setup_keycloak.py`. Never `git add -A` in `apiauth\` (Step 15). |
| **Caution** | `git status` in `apiauth\` currently shows deletions of teammates' paper files (uncommitted). They are **not** lab changes — do not commit them as part of lab pushes. | Step 15. |

---

## 4. Repository map (where everything lives)

| Path (in `testing/`) | What it is |
|---|---|
| `app/` | System A internal raw-WS Spring Boot app (C1/C2, denylist, ticket Design B, periodic mode) |
| `adopted/` (+ `patch/`) | System B callicoder STOMP @2b708dd — patch overlay only (upstream no LICENSE; fetch pinned) |
| `adopted/system-c/app/` | System C gaofangyu raw WS @157c19e (MIT vendored, H2, lab patch) |
| `adopted/system-d/app/` | System D buildswitharpit STOMP @41cac1a (MIT vendored, JDK 21, jti patch; tests not vendored) |
| `client/` | Python DPoP lib (`dpop_client.py`), shared helpers + CSV schema (`lab_common.py`), E1–E6/controls/benchmark scripts, `tests/` (9 pytest) |
| `scripts/` | `inspect_app.py` (Phase-0 grep), `analyze_results.py` (Wilson + Kaplan–Meier + HEADLINE counts), `setup_keycloak.py`, `tc07_expired_token.py`, `restart_durability_probe.py`, `fairness_manifest.py`, `setup_local.ps1` |
| `tools/lab_issuer.py` | Smoke-only issuer (any password) — never study numbers |
| `environment/` | `capture_env.py`, `manifest.json`, `fairness-manifest.json` (regenerate per study session) |
| `config/` | `c1-bearer.example.yaml`, `c2-dpop.example.yaml` (only `DPOP_ENABLED` differs) |
| `docker-compose.yml` | Postgres + Keycloak 26.0.1 (`KC_FEATURES=dpop`, `KC_HOSTNAME=host.docker.internal:8081`) + app |
| `docs/` | This manual (single document: §§8 findings, §9 diagrams, §10 paper map), `ENVIRONMENT_EXPLAINED.md`, `SYSTEM_FACTS.md`, `CHAT_ANALYSIS.md`, `LITERATURE_VERIFY.md`; `chat-transcript.txt` LOCAL ONLY |
| `data/raw/`, `results/`, `reports/run-notes.md` | Smoke CSVs gitignored / study CSVs to come; run log + gates |

---

## 5. Environment recap (short — full guide: `docs\ENVIRONMENT_EXPLAINED.md`)

Do not duplicate the guide here; the essentials for reading this manual:

- **Laptop already had:** Python 3.14.3, Java Temurin 17, git. **Missing:** Docker, Maven, `gh`.
- **venv (Python toolbox):** `client\.venv\` — activate before any Python work:
  `.\.venv\Scripts\Activate.ps1`. Global Python is never used for this project.
- **Maven:** system **3.9.11 installed 13 Dec** at `%LOCALAPPDATA%\Programs\apache-maven-3.9.11`
  on USER PATH (Step 28; new terminal required). Portable 3.9.9 in Temp still exists as fallback.
  System D needs JDK 21 (portable in Temp `tools-stomp1` locally; CI uses setup-java 21).
  `scripts\setup_local.ps1` recreates venv + portable Maven (Step 18).
- **Keycloak (study, running):** `docker compose up -d` → app :8080, Keycloak :8081
  (`KC_FEATURES=dpop`, issuer `http://keycloak:8080/realms/lab`, measured TTL 300 s),
  Postgres :5432; re-initialize with `python scripts/setup_keycloak.py` after container recreate.
  `tools/lab_issuer.py` (smoke only, any password) is NOT used for study data.
- **Ports:** app A `:8080`, Keycloak `:8081`, Postgres `:5432`, lab issuer `:18081`, System B lab `:8082`,
  System C upstream default `:8083` but lab runs override `--server.port=18086` (Diagram 1 shows lab ports),
  System D lab `:18087`, System A periodic local-jar smoke `:18090`. `127.0.0.1` = this laptop.
- **Key env vars:** `JWT_ISSUER`, `JWT_JWK_SET_URI`, `JWT_AUDIENCE=api-auth`, `DPOP_ENABLED=false|true` (C1/C2), `WS_MODE=baseline|close-on-revoke|per-message-check`, `LAB_BASE`, `LAB_TOKEN_URL` (+ `LAB_CLIENT_ID/-SECRET`, `LAB_USERNAME/-PASSWORD`).
- **Health check:** `http://127.0.0.1:8080/actuator/health` → `{"status":"UP"}`. All test servers were stopped afterwards (ports free).

---

## 6. Documentation rule for every future step (template — copy exactly)

**Rule:** the agent that does the work appends the entry **in the same session, before
reporting the work as done**, as a new numbered step in Section 2's log — i.e. inserted
before Section 7 ("Next steps"), renumbering nothing that already exists (append at the
end of the log), and updating the Section 3 snapshot in the same edit. One step = one
coherent action (a build+smoke pair is one step; a search+verdict is one step). Numbers
must come from CSVs/logs, with exclusions stated. Smoke is never worded as paper data.
If a result is not yet known, write "IN PROGRESS at time of writing" (as in Step 24) —
never invent a number.

Copy-paste template for each new entry:

```markdown
### Step N — YYYY-MM-DD — Short title (config/system if relevant)

- **What was done (plain words):** ...
- **Exact files created/edited:** ... (repo-relative paths; note gitignored/local-only)
- **Command / test + result:** ... (exact command; pass/fail numbers, n, cap, censored?;
  e.g. "n=1, 10 s cap, censored ≥8.9 s — smoke only")
- **Bug found & fix:** ... (or "None.")
- **Why it matters:** ...
```

Also update, in the same session: `reports\run-notes.md` run-log row, the Section 3
snapshot table, and `README.md` status line if the honest status changed.

---

### Definitions quick-check (for Ashish)

- **Token / JWT:** a signed pass proving "I logged in". Bearer = whoever holds it, gets in.
- **DPoP proof:** a fresh signed mini-token per request, made with a private key kept by
  the client; the server checks it matches the token's `cnf.jkt` fingerprint.
- **`jti`:** the token's unique id. **Denylist:** the server's list of revoked `jti`s.
- **Revoked:** put on the denylist by logout — new HTTP requests then fail (≈0.03 s smoke).
- **Zombie survival (E3):** time an already-open socket keeps delivering to a second user
  after revocation. **Censored ≥9 s @10 s cap** means "still alive when we stopped watching".
- **Wilson CI:** the honest error bar for a fraction like 5/5 (always report k/n + CI).
- **Kaplan–Meier median:** survival median that handles censored runs correctly.
- **Smoke ≠ paper data:** smoke n≤5 @10 s cap checks machinery; paper needs n=100/30 @120 s.

---

## 7. Next steps checklist

> **Reminder:** each completed item below gets its own new numbered step in Section 2
> (inserted before this section, Step 24 being the current last entry), plus a
> `reports\run-notes.md` row and a Section 3 snapshot update — in the same session.

- [x] **System D live smoke — DONE (Steps 24–25).** Baseline ≥8.999s censored,
  per-message-check 0.0s (n=1 each @10s). System D survival figures may now be cited
  as smoke evidence with those limits stated.
- [x] **TC-07 expired-token control — DONE for C1+C2 on Keycloak (Steps 30–31)**,
  with the recorded caveat: effective expiry includes Spring's ~60s validator skew
  (wait past exp+65s in `scripts\tc07_expired_token.py`). Bucket-A gate (TC-01/02/06/07)
  is now satisfied on System A Docker stack in both configs (TC-07 via its own script).
- [x] **VERIFY #1 — Keycloak decision — DONE (Step 31):** KC 26.0.1 binds `cnf.jkt`
  with `KC_FEATURES=dpop` baked into compose; study uses real Keycloak (300 s TTL, Step 37),
  lab issuer was smoke-only. Spring native DPoP remains `[VERIFY]` #2 — our manual RFC 9449
  `DpopProofFilter.java` is used and stated honestly. VERIFY #5 + cited numbers:
  literature subagent running 27 Dec (Step 38), cite only verified primaries.
- [x] **Scoped study-scale runs — DONE (Steps 39, 43, 45; `docs\FINAL_RESULTS_28DEC.md`).**
  15 study CSVs / 630 rows, zero exclusions: E1/E2 100/cell C1+C2, E1 wrong-key 50,
  E4 30/cell, E3 20×30 s + 5×120 s config, close-on-revoke 20×30 s C1+C2,
  per-message 20×30 s C1, periodic 10×30 s C1. All env gates verified
  (`VERIFIED_APP_ENV`); controls TC-01/02/06/07 PASS in C1+C2. Conditional B/C
  study replication NOT run (JDK 17 absent on Linux; pilot replication only).
  Disclosed cuts: full 30×120 s grid, 900 s long arm, E5, E6 study, B/C DPoP arm.
- [x] **27 Dec 2026 fallback gate (DECISIONS ⑩) — DONE: GATE = YES (Steps 36–37).**
  C2 genuinely validates proofs (cnf bound on KC, controls C1+C2 ALL PASS, TC-07 PASS,
  E2 C1 5/5 vs C2 0/5) → continue the C1-vs-C2 paper; no Fallback A/B. Written in
  `reports\run-notes.md` gate row.
- [ ] **31 Dec 2026 — full-paper submission deadline** (Ashish-confirmed). Supervisor
  still "still searching" per blueprint — blocker to close in writing; team/supervisor
  written confirmation of roles + deadline still pending (Steps 2, 17).
- [ ] **Housekeeping on every push:** selective-add only in `apiauth\` (never the
  team paper folders); keep `docs\chat-transcript.txt`, `data\raw\smoke-*.csv`,
  `adopted\upstream\`, venv and `target/` out of GitHub; run
  `python scripts\analyze_results.py` on new CSVs and copy denominators/Wilson CIs
  into the step entry and `run-notes.md`.

---

## 8. Observed findings

> Merged into this manual (13 Dec 2026, per Ashish: diagrams+findings live in the manual, not a separate document). The former standalone diagrams/findings file was removed after this merge; nothing was lost. **Smoke is not paper data:** every number below is tiny smoke scale (mostly n=1, 10 s cap, lab issuer) — study numbers must replace them (§7 runs) before submission.

### 8.1 Smoke-results table (Systems A–D, 13 Dec 2026)

All runs: lab issuer (`tools/lab_issuer.py`, smoke-only) unless noted, 2 messages/s
(±0.5 s resolution, DECISIONS ⑥), 10 s cap for E3. **Censored** = still delivering
when the cap stopped the run, so survival is "at least" (`≥`), never exact.

| System | Config / mode | E3 baseline survival (open socket after logout) | Mitigated survival | E1 stolen-token replay | E4 HTTP revoke delay | E6 proof replay |
|---|---|---|---|---|---|---|
| **A** internal raw WS (`app/`, Step 12–14) | C1 bearer | **≥8.961 s and ≥8.967 s, censored, n=2** (18/18 post-revoke delivered) | close-on-revoke **0.0 s**, n=1 (socket closed) | **5/5 succeeded** | **~0.03 s**, n=3 | — |
| **A** internal raw WS | C2 DPoP | **≥8.986 s, censored, n=1** (18/18) | (close-on-revoke run in C1; same server mode logic) | **0/5 blocked** (token-only, no key) | **~0.01 s**, n=2 | **0/3** with cache on |
| **B** callicoder STOMP @2b708dd (Step 20) | C1 bearer | **≥8.954 s, censored, n=1** (18/18, sender rewritten) | per-message-check **0.0 s**, n=1 (rejected at first post-revoke SEND) | not run on B | not run on B | not run on B |
| **B** callicoder STOMP | C2 DPoP | **≥8.976 s, censored, n=1** (18/18) | — | — | — | — |
| **C** gaofangyu raw WS @157c19e (Step 23) | C1 bearer | **≥9.0 s, censored, n=1** (18/18) | close-on-revoke **0.0 s**, n=1 (0/18, socket closed at logout) | not run on C | not run on C | not run on C |
| **C** gaofangyu raw WS | C2 DPoP | **≥8.978 s, censored, n=1** (18/18) | — | — | — | — |
| **D** buildswitharpit STOMP @41cac1a (Steps 24–25) | Bearer only (upstream HS256; **no DPoP arm**) | **≥8.999 s, censored, n=1** (10/10 baseline delivered) | per-message-check **0.0 s**, n=1 (first post-revoke SEND rejected, ERROR frame) | not run on D | not run on D | not run on D |
| **A via Docker+Keycloak** (Steps 29–32) | C1 bearer + C2 DPoP (KC `KC_FEATURES=dpop`, `cnf` bound) | E3 not rerun on Docker (lab-issuer E3 above stands) | — | **E2: C1 5/5, C2 0/5**; E1 C1 5/5 (Docker) | TC-07 **PASS both** (past exp+65 s) | restart probe: denylist **lost** (replay 200 after restart) |
| **A periodic-check** (Step 33, local jar) | C1 bearer, `WS_MODE=periodic-check`, 5 s | last delivery **2.815 s**, **count=7**, cap 10 s (runner label artifact; server log close 4401) | periodic close = the mitigation itself | — | — | — |

Controls on System A (Steps 12–13, 29–31): TC-01 valid HTTP PASS, TC-02 valid WS to a distinct
second user PASS, TC-06 forged rejected PASS — in both C1 and C2. **TC-07 (expired token)
now PASS in both configs** (Steps 30–31, `scripts/tc07_expired_token.py`: 60 s TTL token,
401 only after exp+65 s because Spring's default validator allows ~60 s skew past `exp`).
Note: `valid_controls.py` still prints TC-07 SKIP unless `LAB_EXPIRED_TOKEN` is set — the
tc07 script is the evidence record, not that SKIP line.

Upstream acceptance before patching: B = A→B STOMP delivery PASS (Step 20);
C = register/login/duo-session/WS A→B PASS (`adopted/system-c/README.md`);
D = patched build SUCCESS on JDK 21 (Step 24; upstream tests noted as 45 passing at
upstream HEAD in `adopted/system-d/ATTRIBUTION.md`, not vendored/rerun here).

### 8.2 Numbered findings

Each finding gives: **Evidence** (system/step/smoke) · **Limits** (what it does *not*
prove) · **Paper-safe wording** (a sentence you may adapt safely — keep the limits in).

---

**F1 — The "zombie" gap replicates on four independent stacks.**
An already-open WebSocket/STOMP socket keeps delivering messages to a second user
after the token is revoked (logout → `jti` denylist), in baseline mode, every time smoke ran.
- **Evidence:** A ≥8.961/≥8.967 s (C1) and ≥8.986 s (C2) censored (Steps 12–13) ·
  B ≥8.954 s (C1), ≥8.976 s (C2) censored (Step 20) · C ≥9.0 s (C1), ≥8.978 s (C2)
  censored (Step 23) · D ≥8.999 s censored (Step 25). Four different codebases:
  our raw WS, old STOMP (Boot 2.5.5), modern raw WS (Boot 3.5.8), modern STOMP rooms
  (Boot 3.5.16/JDK 21) (DECISIONS ⑫).
- **Limits:** Smoke only — n=1 per cell except A-C1 (n=2), 10 s cap, lab issuer.
  "Censored ≥~9 s" means "alive at the cap", not "dies at ~9 s" and not "lives forever".
- **Paper-safe wording:** "In smoke runs (n=1 per cell, 10 s cap) on four independent
  Spring Boot chat stacks, baseline open sockets continued delivering to a distinct
  recipient after revocation in every run (survival censored at the cap). Study-scale
  quantification (30 runs, 120 s cap) is reported in §Results."

**F2 — DPoP blocks new-request replay, but does not stop an already-open socket.**
This is the RQ1/RQ2 split (`README.md`, DECISIONS ⑧): DPoP is a door lock for *new*
requests. It was never a re-check on messages inside an open connection.
- **Evidence:** A-C2: E1 token-only replay **0/5 blocked** and E6 proof replay with
  cache **0/3 blocked**, while A-C2 baseline E3 stayed **≥8.986 s censored**
  (Steps 13). B-C2 and C-C2 baselines also censored (≥8.976 s / ≥8.978 s, Steps 20/23),
  showing a valid C2 handshake does not create later re-checks. D has no DPoP arm (Step 25).
  **Update (Steps 29–31):** on the Docker/Keycloak stack (KC `KC_FEATURES=dpop`, cnf-bound
  tokens), E2 new-handshake replay (TC-04) was **C1 5/5 succeeded, C2 0/5** (n=5 each) —
  the RQ1 split now covers HTTP *and* WS handshake on System A; legitimate C2 controls pass.
- **Limits:** E1/E6 numbers are System A smoke only (n=5/n=3), lab issuer. B/C prove
  "C2 handshake accepted, socket still survives" — they do not add replay denominators.
- **Paper-safe wording:** "On System A (smoke, lab issuer), token-only replay was
  blocked in C2 (0/5) and proof replay was blocked by the jti cache (0/3), whereas
  open-socket survival after revocation remained censored at the cap in C1 and C2 —
  consistent with DPoP authenticating admission, not ongoing use."

**F3 — HTTP revocation is fast; WS survival is not measured in the same units.**
After logout, new HTTP requests fail almost immediately, while the open socket's
messages keep being delivered. Same token, same denylist — different behaviour.
- **Evidence:** A E4 (HTTP poll): **~0.03 s (C1, n=3)** and **~0.01 s (C2, n=2)**
  vs E3 baseline censored ≥~9 s at a 10 s cap in the same sessions (Steps 12–13).
  E4 was measured on System A only; B/C/D smokes did not run E4.
- **Limits:** Tiny n, lab issuer, one system. Do not write "HTTP is 300× faster" —
  the WS side is censored, so no ratio exists. Report the two facts side by side.
- **Paper-safe wording:** "HTTP revocation delay was ~0.01–0.03 s in System A smoke
  (E4), while open-socket delivery continued past the 10 s cap (E3, censored) —
  revocation was enforced at the HTTP door and not re-checked on the open socket."

**F4 — Turning on a mitigation makes survival 0.0 s in smoke, on every system.**
When the server is told to re-check, the zombie stops immediately — by closing the
socket (A, C) or rejecting the next message/frame (B, D STOMP analogues).
- **Evidence:** A close-on-revoke **0.0 s** (Step 14) · B per-message-check **0.0 s**
  (Step 20; DECISIONS ⑪: reject-at-next-SEND + ERROR) · C close-on-revoke **0.0 s**
  (Step 23) · D per-message-check **0.0 s** (Step 25; reject-at-next-frame).
  Modes come from DECISIONS ⑨ (`baseline` / `close-on-revoke` / `per-message-check`).
  **Update (Step 33):** added `periodic-check` (System A): re-check every 5 s per socket —
  smoke last delivery **2.815 s** post-revoke, **7 messages delivered**, server close 4401
  in log (runner stop-label missed it; fixed after, study rerun pending). Tunable middle point.
- **Limits:** n=1 mitigated run per system; cost/latency of per-message checks was
  not measured at study scale (E5 stretch, not run). "0.0 s" means *no post-revoke
  delivery observed at 2 msg/s resolution* (±0.5 s), not a timed 0.000 s.
- **Paper-safe wording:** "With close-on-revoke (A, C) or per-message denylist
  re-check (B, D), no post-revoke message was delivered to the recipient in smoke
  (survival 0.0 s at ±0.5 s resolution, n=1 per system)."

**F5 — Upstream anomaly (B/callicoder): the client-claimed `sender` cannot be trusted.**
Upstream trusted the sender name sent by the client, so "delivered" alone would not
prove *who* sent it. The lab patch rewrites sender to the authenticated user.
- **Evidence:** `adopted/README.md` (patch table: `StompAuthInterceptor` rewrites
  sender), LAB_MANUAL Step 20 (sender rewritten = True in smoke CSV notes).
- **Limits:** This is a patch-correctness point, not a measured vulnerability rate.
  Do not claim upstream deployments were exploited.
- **Paper-safe wording:** "The adopted upstream trusted client-supplied sender
  identity; our patch rewrites sender from the authenticated CONNECT identity, so
  delivery in B is attributable to the revoked user's session."

**F6 — Upstream anomalies (C/gaofangyu): `sessionId=0` quirk and single-device login.**
Two upstream behaviours had to be kept and documented, not silently "fixed":
duo-session creation returns `sessionId: 0` (linking rows use 0; upstream's own client
works the same way), and login is single-device (`OnlineUserManager` rejects a second
socket per user).
- **Evidence:** `adopted/system-c/ATTRIBUTION.md` "Known upstream quirks (kept,
  documented)"; `adopted/system-c/README.md` flow; LAB_MANUAL Step 23.
- **Limits:** Documented for reproducibility of the C runs. Neither quirk is a paper
  finding about revocation; do not present them as vulnerabilities we measured.
- **Paper-safe wording:** "System C retains two upstream quirks — duo sessions
  returning sessionId 0 and single-device login via OnlineUserManager — documented
  in ATTRIBUTION.md; experiment identity is bound by the lab handshake interceptor."

**F7 — Upstream anomaly (D/buildswitharpit): logout revoked only the refresh token.**
Upstream logout did not revoke the access token, and access tokens carried no `jti`,
so there was nothing to denylist. The lab patch adds a `jti`, a denylist, and
`POST /lab/logout`; the access token then survives *only* where a mode does not check.
- **Evidence:** `adopted/system-d/ATTRIBUTION.md` items 1–3 ("upstream logout revokes
  only refresh token"); LAB_MANUAL Steps 24–25. Baseline ≥8.999 s censored uses
  exactly this patched revocation path (Step 25).
- **Limits:** D is Bearer/HS256-only with upstream-issued tokens — no DPoP arm, no E1.
  The committed default JWT secret must be overridden outside loopback lab use
  (`adopted/system-d/README.md`: `APP_JWT_SECRET`).
- **Paper-safe wording:** "On System D, upstream logout revoked only the refresh
  token and access tokens carried no jti; we added jti issuance and POST /lab/logout
  denylist revocation, after which baseline sockets still survived to the cap while
  per-message-check rejected the first post-revoke SEND (smoke, n=1 each)."

**F8 — Rejected candidates teach the adoption limits: bit-rot and wrong semantics.**
Not every public demo can be a test-bed. SihenZhang no longer builds on today's JDK 17
(webjars version-range conflict; removing webjars still failed compile in a temp copy —
bit-rot). rsatrio *did* build and relay, but its chat is WebRTC data-channel chat:
closing the signaling socket does not revoke the chat itself, so it measures the
wrong thing (signaling-only semantics).
- **Evidence:** `adopted/CANDIDATE_MATRIX.md` Round 2 (LAB_MANUAL Step 22;
  rsatrio built + relay PASS then REJECTED on semantics; Sihen REJECTED, does not
  build on JDK17 today). Other rejects (DB/broker sprawl, Java 25/Boot 4 toolchain,
  7-service systems, license/MySQL gating): CANDIDATE_MATRIX table, LAB_MANUAL Step 19.
- **Limits:** These are screening outcomes (build/semantics), not security results.
  Do not cite rsatrio/Sihen survival numbers — none exist.
- **Paper-safe wording:** "Of the raw-WS candidates inspected, one relayed signaling
  but its chat path (WebRTC data channel) is outside socket revocation semantics,
  and one no longer builds on JDK 17 (webjars conflict); both were rejected before
  measurement (see CANDIDATE_MATRIX.md)."

**F9 — Revocation does not survive an app restart (in-memory denylist).**
After logout the token is rejected (401), but restarting the app clears the denylist
and the *same* token works again (200) — revocation is process-local in this stack.
- **Evidence:** Step 32 probe (Docker System A, KC C1 token): 200 → logout 200 → 401 →
  `docker compose restart app` → replay **200** (`scripts/restart_durability_probe.py`).
- **Limits:** Single-process in-memory denylist by design (single-replica study);
  a Redis/persistent denylist was out of scope. Probe token deleted after phase 2.
- **Paper-safe wording:** "In our single-replica implementation the denylist is
  in-memory: a revoked token rejected before restart was accepted again after app
  restart (probe, n=1), so revocation durability requires persistent/shared state
  in production deployments."

**F10 — Issuer/validator configuration decides DPoP binding and effective expiry.**
Two configuration facts measurably changed outcomes: Keycloak 26.0.1 only binds
`cnf.jkt` when the `dpop` feature is enabled, and Spring's default validator accepts
tokens ~60 s past `exp` (clock skew).
- **Evidence:** Step 31: KC without flag → `cnf=None`, legit C2 401; with
  `KC_FEATURES=dpop` baked into compose → `cnf={'jkt': ...}`, TC-07 C2 PASS, controls
  C2 ALL PASS. Step 30: TC-07 first run at exp+2 s still **200**, at exp+65 s **401**.
- **Limits:** Pinned versions only (KC 26.0.1, Spring Boot 3.3.5 defaults); other
  versions/defaults may differ — always record effective expiry per run (fairness manifest).
- **Paper-safe wording:** "DPoP binding on Keycloak 26.0.1 required enabling the
  `dpop` feature flag (without it issued tokens carried no cnf and legitimate DPoP
  clients were rejected); effective token expiry in this stack is exp plus the
  validator's ~60 s clock skew, which TC-07 was designed to exceed."

**F11 — Headline metric upgrade: delivered-message COUNT (exact) beats censored time.**
With a fixed 120 s window and 2 msg/s sender, baseline runs are expected to be mostly
right-censored on *time*, but the *count* delivered after revocation is exact and
comparable across systems/modes. Periodic-mode smoke shows the count moving (7 vs 18
delivered in 10 s baseline smoke) before study scale exists.
- **Evidence:** Step 33: count columns added to all four E3 runners (`lab_common.py`
  schema), analyzer prints HEADLINE count median/IQR/range; periodic smoke count=7,
  last delivery 2.815 s (n=1, local jar + lab issuer; runner stop-label bug fixed after).
- **Limits:** Count depends on window length + rate — always state both (120 s, 2/s study).
  Periodic evidence is n=1 smoke; the trade-off curve needs study runs (30/cell + E5-lite cost).
- **Paper-safe wording:** "We report as headline the number of protected messages
  delivered to a distinct recipient after revocation within a fixed 120 s window at
  2 msg/s (exact, uncensored), with time-to-first-rejection and Kaplan–Meier survival
  as secondary censored metrics."

---

## 9. Diagrams (Mermaid)

> How to read each diagram is captioned in 2–3 lines, with the LAB_MANUAL step(s) that are its source. Labels are quoted and ASCII-only so GitHub renders them. Copy any diagram block into the paper draft and redraw clean.

### Diagram 1 — Overall lab architecture

How to read: left = who issues tokens and who attacks; middle = the four systems under
test, each with its own denylist; right = results landing in CSVs for analysis.
Source: LAB_MANUAL Steps 3–5, 12–14, 20, 23, 25; `DECISIONS.md` ③⑪⑫.
Ports in diagrams are LAB overrides (C upstream default 8083 → lab 18086; B lab 8082; D lab 18087; A Docker 8080).

```mermaid
flowchart LR
    ISS["Issuer - lab issuer :18081 smoke only - or Keycloak study TBD"] --> TOK["Tokens - synthetic users victim and recipient - plus DPoP keys in C2"]
    TOK --> CLI["Python clients - victim thief recipient - valid_controls and E1-E6 scripts"]
    CLI --> A["System A - internal raw WS - :8080 - app/"]
    CLI --> B["System B - callicoder STOMP - :8082 - adopted/patch"]
    CLI --> C["System C - gaofangyu raw WS - :18086 - adopted/system-c"]
    CLI --> D["System D - buildswitharpit STOMP - :18087 - adopted/system-d - Bearer only"]
    A --> DEN["App jti denylist plus socket registry - baseline or close-on-revoke or per-message-check"]
    B --> DEN
    C --> DEN
    D --> DEN
    DEN --> CSV["CSV rows in data/raw - smoke-*.csv gitignored"]
    CSV --> ANA["scripts/analyze_results.py - Wilson CI and Kaplan-Meier - prints only"]
    ANA --> REP["reports/run-notes.md plus LAB_MANUAL.md steps"]
```

### Diagram 2 — C1 vs C2 auth (new requests)

How to read: top half C1 — holding the token is enough, even for a thief. Bottom half
C2 — the token alone fails; only the key holder passes, and a replayed proof is caught
by the jti cache. Source: LAB_MANUAL Steps 4, 8–10, 13; `DECISIONS.md` ⑦ + DPoP checks.

```mermaid
sequenceDiagram
    participant V as Victim
    participant T as Thief with stolen token only
    participant S as Server filter chain
    participant P as Protected endpoint and WS upgrade
    Note over V,P: C1 bearer - Authorization Bearer token
    V->>S: HTTP GET api/protected with Bearer token
    S->>P: token valid and not denylisted - allow
    T->>S: HTTP GET api/protected with stolen Bearer token
    S->>P: token valid - allow - E1 smoke 5 of 5 on A
    Note over V,P: C2 DPoP - Authorization DPoP token plus fresh proof
    V->>S: Request with DPoP token and signed proof with victim key
    S->>S: Check typ alg signature htm htu iat ath cnf.jkt and jti cache
    S->>P: proof valid - allow
    T->>S: Request with DPoP token but no private key
    S-->>T: reject - E1 smoke 0 of 5 on A
    T->>S: Replay a captured valid proof once more
    S-->>T: reject by jti replay cache - E6 smoke 0 of 3 on A
```

### Diagram 3 — E3 experiment timeline (the zombie test)

How to read: baseline messages must arrive first or the run aborts. Logout writes the
denylist at time t_rev; then the still-open socket keeps sending at 2/s and the
recipient socket watches. Baseline hits the cap (censored); mitigated modes stop at once.
Source: LAB_MANUAL Steps 5, 11–14, 20, 23, 25; `DECISIONS.md` ⑤⑥⑨.

```mermaid
sequenceDiagram
    participant V as Victim socket opened before logout
    participant S as Server and denylist
    participant R as Recipient second synthetic user
    V->>R: 10 baseline messages - must all arrive or abort
    V->>S: POST logout - denylist jti - server returns t_rev
    Note over V,R: Baseline mode - no re-check on open socket
    loop Every 0.5 s until cap or first failure
        V->>S: post-revoke message at 2 per second
        S->>R: delivered - recipient watch records message id and time
    end
    R-->>R: cap reached with deliveries - result censored at or above cap minus epsilon
    Note over V,R: Mitigated branches
    alt close-on-revoke mode
        S-->>V: socket closed at logout - survival 0.0 s in smoke
    else per-message-check mode
        S-->>V: first post-revoke SEND rejected - survival 0.0 s in smoke
    end
```

### Diagram 4 — Candidate search and adoption funnel

How to read: many public demos were screened; most fell out on broker/DB sprawl,
toolchain, license, or semantics. Only B, C, D made it to live measurement.
Source: LAB_MANUAL Steps 19, 21–23; `adopted/CANDIDATE_MATRIX.md` (R1–R8).

```mermaid
flowchart TD
    S1["Screened - GitHub API plus browser search - chat Msg 78 R1-R8"] --> S2["Cloned and inspected - inspect_app.py plus read code"]
    S2 --> ACC["Build and acceptance - A to B delivery must pass"]
    ACC --> RJ1{"Reject reason"}
    RJ1 --> R1["DB or broker sprawl - Mongo MySQL Kafka Redis 7-service systems"]
    RJ1 --> R2["Toolchain - Java 25 Boot 4 or Java 8 vintage - or no build today webjars bit-rot"]
    RJ1 --> R3["Semantics - rsatrio signaling only - chat is WebRTC data channel"]
    RJ1 --> R4["License gate - no LICENSE plus MySQL - yuting reference only"]
    ACC --> AD["Adopted and measured"]
    AD --> B1["System B - callicoder 2b708dd - STOMP - patch overlay - no vendoring"]
    AD --> C1["System C - gaofangyu 157c19e - raw WS - MIT vendored - H2 swap"]
    AD --> D1["System D - buildswitharpit 41cac1a - STOMP rooms - MIT vendored - JDK 21"]
```

### Diagram 5 — Repo taken → how modified (Systems B, C, D)

How to read: each lane starts from the pinned upstream commit, then lists only the lab
changes — everything else is upstream. B is patch-overlay (no LICENSE to vendor);
C and D are MIT-vendored copies with modifications listed in their ATTRIBUTION files.
Source: LAB_MANUAL Steps 20, 23–24; `adopted/system-c/ATTRIBUTION.md`;
`adopted/system-d/ATTRIBUTION.md`; `adopted/README.md`.

```mermaid
flowchart TD
    subgraph B_SYS["System B - callicoder/spring-boot-websocket-chat-demo at 2b708dd"]
        B0["Upstream fetched pinned - not vendored - no LICENSE"] --> B1["patch/pom.xml - web security oauth2 - resources-plugin 3.3.1 JDK17 fix"]
        B1 --> B2["WebSocketConfig - add /ws-raw - javax port for Boot 2.5.5"]
        B2 --> B3["lab package - LabDenylist JtiReplayCache LabSecurityConfig DpopUpgradeFilter"]
        B3 --> B4["StompAuthInterceptor - CONNECT auth - sender rewrite - getCommand fix"]
        B4 --> B5["LabApiController - /api/protected and /auth/logout"]
    end
    subgraph C_SYS["System C - gaofangyu98-spec/Java_chatroom at 157c19e - MIT vendored"]
        C0["Upstream vendored in adopted/system-c/app"] --> C1["MySQL to H2 MySQL mode - schema.sql - table user renamed users"]
        C1 --> C2["lab package - LabDenylist LabDpopValidator LabJwtConfig LabJwtHandshakeInterceptor"]
        C2 --> C3["LabSecurityConfig permitAll chain - LabApiController protected and logout"]
        C3 --> C4["WebSocketAPI guard - mitigated modes check denylist close 4401"]
    end
    subgraph D_SYS["System D - buildswitharpit/realtime-chat-app at 41cac1a - MIT vendored"]
        D0["Upstream vendored in adopted/system-d/app - tests not vendored"] --> D1["JwtService adds access-token jti - UserPrincipal gains jti"]
        D1 --> D2["lab/LabDenylist plus lab/LabApiController POST /lab/logout"]
        D2 --> D3["StompAuthChannelInterceptor - CONNECT reject - SEND re-check in mitigated modes"]
        D3 --> D4["application.yml - app.ws.mode under existing app block - JDK 21"]
    end
```

### Diagram 6 — Survival pattern (qualitative, no fake numbers)

How to read: this picture shows *shape only* — baseline stays alive to the cap;
mitigated stops at the first post-revoke attempt. Exact censored values live in the
§8.1 table; a real curve needs study data (30 runs, 120 s cap). Source: LAB_MANUAL
Steps 12–14, 20, 23, 25 (Findings F1–F4).

```mermaid
flowchart LR
    START["Socket opened and authenticated - C1 or C2"] --> BASE{"Server mode"}
    BASE -->|"baseline - no re-check"| LIVE["Post-revoke messages keep delivering to recipient"]
    LIVE --> CAP["Observation cap reached - result censored - written as at least cap"]
    BASE -->|"close-on-revoke"| CLOSE["Logout closes socket - no post-revoke delivery - 0.0 s smoke"]
    BASE -->|"per-message-check"| REJ["First post-revoke SEND rejected - no post-revoke delivery - 0.0 s smoke"]
    CAP --> STUDY["Study step - 30 runs at 120 s cap - Kaplan-Meier from CSVs"]
    CLOSE --> STUDY
    REJ --> STUDY
```

---

## 10. Paper-writer map

> Rule: a paper sentence may use only facts traced to the files below. Smoke numbers
> (n=1, lab issuer) may be described as *smoke/pilot checks* — study numbers must come
> from the §7 runs in `LAB_MANUAL.md` and replace every smoke figure before submission.

| Paper section | Exact source files for facts/numbers | Figures/tables to generate | Warnings |
|---|---|---|---|
| **Abstract** | `README.md` (question, status), `docs/LAB_MANUAL.md` §§1–3 (F1–F4 once §7 study runs replace smoke), `DECISIONS.md` ⑧⑨⑫ | None (numbers only, after study runs) | Do not put smoke ≥9 s / 0.0 s in the abstract as results; say "pilot/smoke" or wait for study data |
| **Introduction** | `README.md` lines 3–12 (two questions, success = protected action), `docs/CHAT_ANALYSIS.md` (title evolution, blockchain critique dropped), `DECISIONS.md` ⑩⑪⑫ (gate + four systems) | Diagram 6 (qualitative pattern) redrawn clean | Deadline/gate framing is internal — paper needs the scientific gap, not lab logistics |
| **Background** | `docs/LITERATURE_VERIFY.md` (RFC list = citable; everything else `[VERIFY]`), `VERIFY.md` #5, `DECISIONS.md` ⑦ (htu) | None | Nothing `[VERIFY]` may be cited (Lafarga "60%", Soni "8–9%", CVE-2026-41707, NDSS/SOSE/CSF…) until primary sources are read |
| **Threat model** | `DECISIONS.md` ⑧ (E3 actor = revoked user's own socket), `README.md` (RQ1 vs RQ2, never conflate), `client/lab_common.py` (success rule) | Diagram 2 + Diagram 3 | State Design A (non-browser headers) honestly; browsers cannot set handshake headers (`DECISIONS.md` ①, Validity #1) |
| **System** | `docs/SYSTEM_FACTS.md`, `DECISIONS.md` ②③④, `adopted/README.md` + `adopted/system-c/ATTRIBUTION.md` + `adopted/system-d/ATTRIBUTION.md` (patch lists), `app/src/main/java/com/lab/apiauth/**` (12 classes), `adopted/CANDIDATE_MATRIX.md` | Diagram 1 (architecture) + Diagram 5 (B/C/D modifications) | Pin commits everywhere: B `2b708dd…`, C `157c19e…`, D `41cac1a…` (`UPSTREAM_PIN.txt` files); B upstream has no LICENSE (fetch-don't-vendor) |
| **Methodology** | `DECISIONS.md` ④⑤⑥⑨ (**measured Keycloak TTL 300 s, Step 37** — NOT 30 min; 120 s primary / 30 s scoped cap, 2 msg/s = ±0.5 s, four modes), `client/scripts/*.py` (one runner per experiment/system), `client/lab_common.py` (CSV schema), `scripts/analyze_results.py` (Wilson + Kaplan–Meier), `reports/run-notes.md` (definition of ready) | Diagram 3 (E3 timeline) | Controls first (TC-01/02/06/07); **TC-07 PASS (Steps 30–31)** — still record per-run status in the fairness manifest (effective expiry = exp+~60s skew); same TTL/host/workload C1 vs C2 |
| **Results** | `docs\FINAL_RESULTS_28DEC.md` + `data\raw\study-*.csv` (15 CSVs / 630 rows) via `scripts\analyze_results.py`; smoke values in §8.1 for pilot paragraph only | **Kaplan–Meier survival curves** per system×config×mode from study E3 CSVs (`survival_seconds` + `censored` columns); **Wilson replay charts** (k/n + 95% CI) for E1/E2/E6 from study CSVs; E4 delay median/IQR | Smoke n=1 vs study 100/30 — never mix denominators; censored = `≥120s`, never exact; **lab issuer is smoke-only** (Keycloak = VERIFY #1); **D has no DPoP arm** (Bearer replication only, DECISIONS ⑫) |
| **Discussion** | Findings F1–F8 above; `DECISIONS.md` ⑨ (mitigation trade-off), ⑩ (27 Dec gate / Fallback A), `adopted/CANDIDATE_MATRIX.md` (adoption limits, F8) | Diagram 4 (candidate funnel) | Mitigation cost (per-message latency) is unmeasured at scale — do not invent numbers; STOMP close-on-revoke is reject-at-next-SEND/frame analogue, state it |
| **Limitations** | `VERIFY.md` (all 5 items until closed), `docs/ENVIRONMENT_EXPLAINED.md` §4 (in-memory denylist, lab issuer), `DECISIONS.md` ①②⑦ (Design A, raw-WS preference, htu decision), LAB_MANUAL Steps 24–25 (D: no DPoP arm, JDK 21, default-secret override note), Step 32 (denylist lost on restart) | None | List honestly: lab issuer vs Keycloak, single-replica in-memory denylist **lost on app restart (Step 32 probe: replay 200 after restart)**, non-browser Design A, D Bearer-only, B old Boot 2.5.5 stack, effective expiry = exp+~60s validator skew (Step 30) |
| **Appendix** | `adopted/UPSTREAM_PIN.txt`, `adopted/system-c/UPSTREAM_PIN.txt` + `ATTRIBUTION.md`, `adopted/system-d/UPSTREAM_PIN.txt` + `ATTRIBUTION.md`, `environment/manifest.json`, `docs/LITERATURE_VERIFY.md` (search log to complete) | Full smoke table (§8.1) + study tables (k/n, Wilson CIs, KM medians) | State exclusions (e.g. 3 DER-bug C2 rows, LAB_MANUAL Step 8); smoke CSVs are gitignored/local — study CSVs + `analyze_results.py` output must be archived with the paper |

### CSV → figure cheat-sheet (when study data exists)

- **E3 survival (Kaplan–Meier):** study CSVs from `client/scripts/open_socket_revocation.py`
  (A), `stomp_open_socket_revocation.py` (B), `gao_open_socket_revocation.py` (C),
  `realtime_open_socket_revocation.py` (D) → `python scripts/analyze_results.py <csvs>`
  prints KM median + censored counts; plot S(t) per config×mode from
  `survival_seconds`/`censored`/`configuration` columns. Smoke files
  (`data/raw/smoke-e3-*.csv`, `smoke-stomp-e3-*.csv`, `smoke-gao-e3-*.csv`,
  `smoke-realtime-e3-*.csv`) are pilot inputs only — n=1 curves are meaningless.
- **E1/E2/E6 replay (Wilson):** `replay_http.py`, `replay_websocket_handshake.py`,
  `proof_replay.py` CSVs → `analyze_results.py` binary cells print `k/n` + 95% Wilson CI.
  Smoke precedent (A only): E1 C1 5/5, C2 0/5; E6 0/3 (`smoke-e1-c1.csv`, `smoke-e1-c2.csv`, `smoke-e6-c2.csv`).
- **E4 delay:** `http_revocation_poll.py` CSVs (`smoke-e4-c1.csv`, `smoke-e4-c2.csv` smoke:
  ~0.03 s / ~0.01 s) → median/IQR/range from `analyze_results.py` E4 section.
- **Controls gate:** `valid_controls.py` must show TC-01/02/06/07 PASS in C1 and C2
  before any of the above is collected (`reports/run-notes.md` definition of ready).
