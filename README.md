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
    ├── client/                Python DPoP client (jwcrypto), E1–E6 scripts, controls,
    │                          benchmark harness, pytest suite
    ├── scripts/               inspect_app.py (Phase-0 grep), analyze_results.py
    │                          (Wilson CIs, Kaplan–Meier median for censored survival)
    ├── tools/lab_issuer.py    minimal issuer for LOCAL SMOKE ONLY (not the study issuer)
    ├── environment/           capture_env.py → manifest.json (pinned-version record)
    ├── config/                c1-bearer / c2-dpop example configs (only DPOP_ENABLED differs)
    ├── docs/                  SYSTEM_FACTS (Phase-0 sheet), LITERATURE_VERIFY log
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
- ✅ **Two systems replicate the gap**: System B (adopted public callicoder STOMP app + patch)
  shows the same censored ≥8.9s baseline survival in C1/C2 and 0.0s with per-message-check
  (smoke n=1 each). See `testing/adopted/`. Search inspected 9+ repos — no raw-WS candidate
  passes all adoption gates; trade-offs documented in `testing/adopted/CANDIDATE_MATRIX.md`.
- ✅ Live **smoke** (tiny n, lab issuer): TC-01/02/06 pass in C1 and C2 (TC-07 SKIP —
  needs a genuinely expired token); stolen bearer token replayed 5/5 in C1, blocked 0/5 in C2;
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

## Team (per blueprint — ownership conflict to resolve, see VERIFY.md)
Ashish · Rajnish Singh · Katyayani Jaiswal · Nishant
