# api-auth — The Zombie Token lab

Empirical study (blueprint: `../DPoP_WebSocket_Research_Execution_Blueprint.md`):
**After a token is revoked, how long does an already-open WebSocket keep
working — and does DPoP change that, vs bearer JWT?**

Two *separate* questions (never conflate):
1. **Stolen-token replay** — attacker has the token, no DPoP key. HTTP + new WS handshake. (E1/E2, RQ1)
2. **Open-connection revocation** — socket authenticated *before* revocation keeps sending. (E3, RQ2 — primary)

Success = **protected action completed** (data returned / message delivered to a
second synthetic user), never just HTTP 200 / handshake accepted.

## Layout
```
api auth/
  app/          System A (internal): Spring Boot raw-WS system-under-study (C1/C2, denylist)
  adopted/      System B (adopted public app): callicoder@2b708dd STOMP demo + our patch overlay
                (upstream fetched pinned by script, not vendored — see adopted/README.md)
  adopted/system-c/  System C: gaofangyu Java_chatroom @157c19e (raw WS, Boot 3.5.8, MIT vendored+H2+lab patch)
  adopted/system-d/  System D: buildswitharpit realtime-chat-app @41cac1a (STOMP, Boot 3.5.16/JDK21, MIT vendored+jti denylist patch)
  docs/LAB_MANUAL.md  step-by-step manual: EVERY step/edit/test documented (append new step same-session, template §6)
  client/       Python test clients + DPoP proof lib + experiment scripts + tests
  scripts/      inspect_app.py (Phase-0 grep), analyze_results.py (Wilson etc.)
  environment/  capture_env.py -> manifest.json (pinned versions, git hash)
  config/       c1-bearer / c2-dpop example configs
  docs/         SYSTEM_FACTS.md (Phase 0 sheet), LITERATURE_VERIFY.md
  DECISIONS.md  the 10 refinements applied to the blueprint (read first)
  VERIFY.md     5 make-or-break unknowns — must be verified before citing/running
  docker-compose.yml   pinned images (never :latest)
  data/raw/     raw CSVs (no secrets, ever)
  reports/      run-notes.md
```

## Status (honest, 28 Dec 2026 — CORE STUDY COMPLETE)
- ✅ **System A core study DONE: 15 study CSVs / 630 rows, zero exclusions** (`data/raw/study-*.csv`).
  Keycloak 26.0.1 (`KC_FEATURES=dpop`, measured TTL 300 s), 27 Dec gate = YES.
  **RQ1:** C1 100/100 vs C2 0/100 (HTTP + WS handshake, Wilson 96.3–100% vs 0–3.7%).
  **RQ2:** baseline post-revoke delivered counts C1 54/215, C2 55/218 (30 s / 120 s caps,
  all censored); HTTP revocation 0.01 s. **Mitigations:** close-on-revoke & per-message 0 msgs
  (0.00 s), periodic 5 s median 7 msgs (2.76 s). See `docs/FINAL_RESULTS_28DEC.md` and
  `docs/PAPER_DRAFT.md`. Full step log: `docs/LAB_MANUAL.md` (Steps 1–46).
- ✅ 9/9 Python tests pass (DPoP client, Wilson, Kaplan–Meier). `mvn package` **BUILD SUCCESS**.
  System Maven 3.9.11 + Docker Desktop 4.102.0 installed (13 Dec, Step 28).
- ✅ **Live smoke run** (lab issuer `tools/lab_issuer.py` — smoke only, not the study issuer):
  TC-01/02/06 PASS in C1 and C2, TC-07 PASS via `scripts/tc07_expired_token.py` (past exp+60s skew);
  E1 stolen bearer 5/5 vs C2 token-only 0/5; E6 proof-replay w/cache 0/3;
  E4 delay ~0.03s C1 / ~0.01s C2 (tiny n); E3 baseline survival censored ≥~9s at a 10s cap in
  both C1 and C2; close-on-revoke → 0.0s (socket closed). **Smoke ≠ paper data** — see `reports/run-notes.md`.
  Smoke CSVs are gitignored. Bugs found+fixed by smoke: DER length in DPoP verify, `Bearer`/`DPoP`
  scheme resolver, per-user DPoP keys, TC-02 distinct recipient identity.
- ✅ **System B adopted** (13 Dec): public callicoder STOMP demo @2b708dd + identical-semantics
  patch — baseline E3 censored ≥8.9s in C1 and C2, per-message-check 0.0s (smoke, n=1 each).
  Two systems now replicate the same zombie gap. See `adopted/` + `docs/ENVIRONMENT_EXPLAINED.md`.
- ✅ **Systems C+D adopted & smoke-verified** (13 Dec): C gaofangyu raw-WS (MIT) C1 ≥9.0s /
  C2 ≥8.978s censored, close 0.0s; D buildswitharpit STOMP (MIT, JDK21) baseline ≥8.999s
  censored, per-message 0.0s. Four independent replications. Full step log: `docs/LAB_MANUAL.md`.
- ⛔ Remaining before 31 Dec: supervisor/team written confirmation (`VERIFY.md`); B/C/D
  replication remains **smoke/pilot only** (4 independent stacks, n=1–2, 10 s cap — JDK 17
  unavailable on Linux for study-scale B/C builds); literature systematic review incomplete
  (`docs/LITERATURE_SEARCH_LOG.md` — "60%", "8–9%", CVE-2026-41707 excluded as unverified).
- No Spring Boot repo was present in `Downloads/` (no `pom.xml`/`build.gradle` to depth 3),
  so `app/` is a fresh implementation of the blueprint design, not the team's original app.

## Quick start (Python side — works without Docker/Maven)
```powershell
cd "api auth\client"
python -m venv .venv; .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
pytest tests/ -v          # DPoP proof unit tests
cd ..; python scripts\inspect_app.py <path-to-existing-app>   # VERIFY #3
python environment\capture_env.py                              # Phase 1 manifest
```

## Quick start (server side — once Maven/Docker available)
```powershell
cd "api auth"
docker compose up -d            # Keycloak + Redis + app (pinned tags)
# or: cd app; mvn spring-boot:run   (needs Maven; then Keycloak via compose)
python client\scripts\valid_controls.py --config bearer   # TC-01/02/06/07 FIRST
```
**Controls before attacks:** TC-01 valid HTTP, TC-02 valid WS, TC-06 forged,
TC-07 expired must pass before any E1–E6 number means anything.

## Non-negotiables
- Synthetic users/data only, lab machine only, never expose cache-off profile.
- Never log/store raw tokens, private keys, passwords.
- Same TTL / revocation path / host / workload for C1 and C2 (fairness rule).
- Report denominators + 95% Wilson CI; censored survival as `≥120s`, never exact.
- Fallback gate **27 Dec**: if C2/DPoP not genuinely working by then, switch to
  Fallback A (bearer-only paper: C1 + close-on-revoke + per-message check). See DECISIONS.md ⑩.
