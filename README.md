# apiauth

Team research repository. Member paper folders (`Nishant/`, `rajnish singh/`, `Katyayani /Papers`)
hold the literature corpus and are preserved as-is. **All executable lab work lives in
[`testing/`](testing/)** — see its
[README](testing/README.md),
[decisions](testing/DECISIONS.md), and
[verification checklist](testing/VERIFY.md).

## The study — "The Zombie Token"
Empirical lab study (spec: `DPoP_WebSocket_Research_Execution_Blueprint.md`, team plan `dpop_study_v2.pdf`):

> After a user's access token is revoked, how long does an already-open WebSocket keep
> working — and does DPoP-bound tokens (RFC 9449) change that, versus bearer JWT?

Two distinct questions (never conflated):
1. **Stolen-token replay** — attacker has the token, no DPoP key → HTTP + new WS handshake (E1/E2).
2. **Open-connection revocation** — socket authenticated *before* revocation keeps sending (E3, primary).

Success = **protected action completed** (data returned / message delivered to a second
synthetic user) — never just HTTP 200. Core design choices: `jti` denylist revocation,
30-min token TTL, 120 s capped E3 window with right-censoring (2 msg/s ⇒ ±0.5 s resolution),
`htu` = `http(s)://host/path` (DECISIONS ⑦), non-browser Design-A headers + browser ticket
Design-B, raw WS (not STOMP), two mitigations (close-on-revoke, per-message-check),
**27 Dec fallback gate** if C2/DPoP is not genuinely working (→ bearer-only paper).

## Repository map
```
apiauth/
├── README.md                  <- you are here
├── .github/workflows/ci.yml   <- Python tests + Maven build on every push
├── Nishant/, rajnish singh/, Katyayani /Papers/   <- literature corpus (unchanged)
└── testing/                   <- THE LAB (all code below)
    ├── app/                   System A (internal): Spring Boot C1 bearer / C2 DPoP,
    │                          protected HTTP, raw WS /ws, jti denylist, ticket endpoint
    ├── adopted/               System B (adopted PUBLIC app): callicoder STOMP demo @2b708dd
    │                          + our identical-semantics patch (fetch-pinned script, patch only)
    ├── adopted/system-c/      System C: gaofangyu Java_chatroom @157c19e (raw WS, Boot 3.5.8/JDK17, MIT vendored + H2 + lab patch)
    ├── adopted/system-d/      System D: buildswitharpit realtime-chat-app @41cac1a (STOMP, Boot 3.5.16/JDK21, MIT vendored + jti patch)
    ├── client/                Python DPoP client (jwcrypto), E1–E6 scripts, controls,
    │                          benchmark harness, pytest suite
    ├── scripts/               inspect_app.py (Phase-0 grep), analyze_results.py
    │                          (Wilson CIs, Kaplan–Meier median for censored survival)
    ├── tools/lab_issuer.py    minimal issuer for LOCAL SMOKE ONLY (not the study issuer)
    ├── environment/           capture_env.py → manifest.json (pinned-version record)
    ├── config/                c1-bearer / c2-dpop example configs (only DPOP_ENABLED differs)
    ├── docs/                  LAB_MANUAL (every step/edit/test, §6 template for future steps),
    │                          §§8–10 inside LAB_MANUAL (observed findings F1–F8 + 6 Mermaid diagrams + paper-writer map),
    │                          SYSTEM_FACTS (Phase-0 sheet), LITERATURE_VERIFY log
    ├── docker-compose.yml     pinned Keycloak/Postgres/Redis/app (never :latest)
    ├── DECISIONS.md           the 10 blueprint refinements, implemented
    ├── VERIFY.md              5 make-or-break unknowns + literature + team blockers
    └── reports/run-notes.md   run log, gates, definition-of-ready
```

## Quick start
Python side (no Docker/Maven needed):
```powershell
cd testing\client
python -m venv .venv; .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
pytest tests/ -v        # 9 tests: DPoP proof gen/verify, Wilson, Kaplan–Meier
```
Server side (JDK 17 + Maven, or Docker):
```powershell
cd testing
docker compose up -d    # Keycloak :8081, app :8080 — set JWT_* env per config/*.example.yaml
# or: cd app; mvn package -DskipTests; java -jar target\api-auth-0.1.0-SNAPSHOT.jar
python client\scripts\valid_controls.py --config bearer   # TC-01/02/06/07 FIRST, always
python client\scripts\valid_controls.py --config dpop
```
Experiment order: controls → E1/E2 replay → E3 open-socket (120 s cap) → E4 HTTP delay
→ stretch E5 load / E6 proof-replay. Analysis:
`python scripts/analyze_results.py data/raw/e1.csv data/raw/e3.csv ...`
(denominators + 95% Wilson CI; censored survival as ≥cap, KM median).

## Verified status (13 Dec 2026 — smoke, not paper results)
- ✅ 9/9 pytest pass · Maven `BUILD SUCCESS` · CI runs both on push.
- ✅ **Docker + system Maven installed; compose stack works**: Keycloak realm `lab`
  (`testing/scripts/setup_keycloak.py`) + System A container — controls ALL PASS via Docker
  (TC-07 PASS via `tc07_expired_token.py`, Steps 30–31), E1 smoke 5/5. Containers left running
  for inspection: app :8080, Keycloak :8081, Postgres :5432.
- ✅ **Four systems replicate the gap** (smoke n=1–2 each, 10s cap): A internal raw-WS ·
  B callicoder STOMP (≥8.9s, per-message 0.0s) · C gaofangyu raw-WS MIT (C1 ≥9.0s / C2 ≥8.978s
  censored, close-on-revoke 0.0s) · D buildswitharpit STOMP MIT/JDK21 (≥8.999s censored,
  per-message 0.0s; no DPoP arm on D). Search inspected 12+ repos in 3 rounds (2 subagents +
  direct clones + Chrome/GitHub) — trade-offs in `testing/adopted/CANDIDATE_MATRIX.md`.
  Every step/edit/test is logged in [`testing/docs/LAB_MANUAL.md`](testing/docs/LAB_MANUAL.md);
  diagrams + observed findings + paper-writer map merged inside `testing/docs/LAB_MANUAL.md` §§8–10 (single manual, no separate doc).
- ✅ Live **smoke** (tiny n, lab issuer + Keycloak Docker stack): TC-01/02/06/07 pass in C1 and C2
  (TC-07 past exp+60 s skew, Steps 30–31); stolen bearer token replayed 5/5 in C1, blocked 0/5 in C2 (E1+E2);
  proof replay with `jti` cache blocked 0/3; HTTP revocation delay ~0.01–0.03 s;
  E3 baseline survival censored ≥~9 s at a 10 s cap in **both** C1 and C2;
  close-on-revoke mitigation → 0.0 s. Smoke data is gitignored; details in
  [`testing/reports/run-notes.md`](testing/reports/run-notes.md).
- ⛔ **No study-scale results yet.** Blueprint numbers (100/30-trial runs) are hypotheses.
  Pending: Keycloak DPoP support for the pinned version, native Spring DPoP support,
  real-app raw-vs-STOMP + logout-revocation inspection (`scripts/inspect_app.py`),
  literature verification (incl. the "60%" and "8–9%" claims, CVE-2026-41707),
  supervisor/ownership/deadline confirmations. See [`testing/VERIFY.md`](testing/VERIFY.md).

## Safety / ethics
Synthetic users and data only, lab machines only, never expose the service or the
cache-off proof-replay profile publicly. Never commit tokens, private keys, passwords,
or `.venv/` (see `testing/.gitignore`). Secrets come from environment variables only.

## Team
Ashish Kumar (JWT/C1 + measurements — confirmed by Ashish 13 Dec 2026; "Angel" in source
chat/blueprint was an error in that material) · Rajnish Singh (DPoP) ·
Katyayani Jaiswal (OAuth2/OIDC + Keycloak) · Nishant (attack scripts, session/cookie)
