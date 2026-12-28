# api-auth — The Zombie Token lab (`testing/`)

See also the repository-root [`README.md`](../README.md) for the full file map and reading guide.

**Owner:** Ashish Kumar · **Status (28 Dec 2026): CORE + DEEP STUDY + 4-SYSTEM REPLICATION COMPLETE.**

Two *separate* questions (never conflate):
1. **RQ1 — Stolen-token replay:** attacker has a copied token, no DPoP key → HTTP (E1) + new WS handshake (E2).
2. **RQ2 — Open-connection revocation:** socket authenticated *before* revocation keeps sending (E3, primary).

Success = **protected action completed** (protected data returned / unique message delivered to a
**distinct second synthetic user**), never HTTP 200 or handshake acceptance alone.

## Start here (reading order)
1. `docs/LAB_MANUAL.md` — single source of truth: Steps 1–53 (every file, command, result, bug/fix,
   exclusion), §8 findings F1–F11, §9 six Mermaid diagrams, §10 paper-writer map.
2. `docs/FINAL_RESULTS_28DEC.md` — all verified statistical tables, reporting discipline, completeness.
3. `docs/PAPER_DRAFT.md` — manuscript using measured numbers only.
4. `docs/INDEPENDENT_AUDIT_28DEC.md` + `docs/LITERATURE_SEARCH_LOG.md` — 7-role audit + verified standards.

## Layout
```
testing/
  app/                  System A (internal): Spring Boot 3.3.5 raw WS /ws, DpopProofFilter, jti denylist, 4 WS modes
  adopted/              System B callicoder @2b708dd STOMP patch overlay + CANDIDATE_MATRIX.md, fetch/apply scripts
  adopted/system-c/     System C gaofangyu @157c19e raw WS (MIT vendored, JDK17, H2 + lab patch, ATTRIBUTION.md)
  adopted/system-d/     System D buildswitharpit @41cac1a STOMP (MIT vendored, JDK21, jti patch, ATTRIBUTION.md)
  client/               dpop_client.py, lab_common.py (CSV schema), scripts/ (E1–E6 runners, controls), tests/ (9 pytest)
  scripts/              analyze_results.py (Wilson/KM/counts), setup_keycloak.py, tc07_expired_token.py,
                        restart_durability_probe.py, fairness_manifest.py, inspect_app.py,
                        study_run_a.ps1 / .sh, study_deep_a.sh, study_replicate_bcd.sh, setup_local.ps1
  tools/lab_issuer.py   SMOKE-ONLY issuer (any password); never for study RQ1/RQ2 numbers
  environment/          capture_env.py, manifest.json, fairness-manifest.json (TTL 300 s, pins)
  config/               c1-bearer / c2-dpop example configs (only DPOP_ENABLED differs)
  docker-compose.yml    pinned Keycloak 26.0.1 (KC_FEATURES=dpop), Postgres, app
  docs/                 LAB_MANUAL (primary), FINAL_RESULTS_28DEC, PAPER_DRAFT, INDEPENDENT_AUDIT_28DEC,
                        LITERATURE_SEARCH_LOG, LITERATURE_VERIFY, SYSTEM_FACTS, ENVIRONMENT_EXPLAINED, CHAT_ANALYSIS
  data/raw/             29 study CSVs (study-*.csv, deep-*.csv = 860 rows) + README.md;
                        excluded-step40-500bug/, excluded-step41-dpopfalse/ (quarantined, preserved, zero rows used);
                        smoke-*.csv (gitignored local pilots)
  reports/run-notes.md  run log, 27 Dec gate = YES, exclusions, definition of ready
  DECISIONS.md          12 decisions (①–⑫), including measured 300 s TTL note
  VERIFY.md             5 unknowns + literature/team blockers (supervisor written confirmation open)
  results/              tables/ and figures/ folders
```

## Verified status (28 Dec 2026 — study-scale, paper data)
- **Controls:** TC-01/02/06/07 PASS in C1 and C2 on Keycloak 26.0.1 (`KC_FEATURES=dpop`, measured TTL 300 s, +~60 s Spring skew); 27 Dec fallback gate = YES.
- **RQ1 (100 trials/cell):** C1 HTTP 100/100 (Wilson 96.3–100%) & WS handshake 100/100; C2 HTTP 0/100 (0–3.7%), wrong-key 0/50, WS handshake 0/100. E4 HTTP revocation median 0.01 s both.
- **RQ2 deep (30×120 s + 5×900 s):** C1 & C2 baseline 218 messages in 120 s (30/30 censored each) and **1,634 messages in 15 minutes** (5/5 censored ≥899.4 s each — sockets survive token expiry).
- **Mitigations:** close-on-revoke (C1/C2, n=30) and per-message-check (C1, n=30) → 0 messages (0.00 s); periodic 5 s (C1, n=10) → 6 messages (2.21 s).
- **Four-system replication (10×30 s each):** A 54 / B 55 / C 55 / D 55 baseline messages, 0 in each mitigation cell.
- **Data:** 29 study CSVs / 860 rows on branch `lab-work`, zero exclusions; quarantined failures preserved separately. pytest 9/9.

## Quick start
```powershell
cd "api auth\client"
python -m venv .venv; .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt; pytest tests/ -v
cd ..\..; docker compose up -d      # app :8080, Keycloak :8081, Postgres :5432
python scripts\setup_keycloak.py    # idempotent realm/client/users
python client\scripts\valid_controls.py --config bearer
python client\scripts\valid_controls.py --config dpop
python scripts\analyze_results.py data\raw\deep-e3-a-c1-long-900s.csv   # one cell CSV at a time
```
Linux batch runners: `bash scripts/study_run_a.sh A2|A3A6`, `bash scripts/study_deep_a.sh`, `bash scripts/study_replicate_bcd.sh B|D` (JDK 17 for B/C, JDK 21 for D).

## Remaining before 31 Dec
Supervisor/team written confirmation (`VERIFY.md`); IEEE formatting + figures; further primary literature verification (unverified "60%", "8–9%", CVE-2026-41707 excluded). Synthetic lab only — no real users, no secrets committed.
