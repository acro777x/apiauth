# apiauth — "The Zombie Token" lab (branch `lab-work`)

**Owner:** Ashish Kumar · **Deadline:** 31 Dec 2026 · **Status (28 Dec 2026): CORE STUDY + DEEP STUDY + 4-SYSTEM REPLICATION COMPLETE.**

Research question: *After a user's access token is revoked, how long does an already-open WebSocket keep performing protected actions, and does DPoP (RFC 9449) change that versus bearer JWT?* Two separate questions — **RQ1** stolen-token replay (HTTP + new WS handshake) and **RQ2** open-connection revocation survival. Success = protected action completed (data returned / message delivered to a **second** synthetic user), never HTTP 200 alone.

> **Start reading here:** [`testing/docs/LAB_MANUAL.md`](testing/docs/LAB_MANUAL.md) is the single source of truth — every numbered step (1–53), exact files edited, commands, results, bugs/fixes, exclusions, **§8 observed findings F1–F11**, **§9 six Mermaid diagrams**, **§10 paper-writer map**. For measured numbers only, read [`testing/docs/FINAL_RESULTS_28DEC.md`](testing/docs/FINAL_RESULTS_28DEC.md). For the manuscript, read [`testing/docs/PAPER_DRAFT.md`](testing/docs/PAPER_DRAFT.md).

## Key measured result (29 study CSVs / 860 rows on this branch)
- **RQ1:** C1 bearer replay **100/100** (95% Wilson 96.3–100%) on HTTP and on new WS handshake; C2 DPoP **0/100** on both (0–3.7%), wrong-key 0/50.
- **RQ2 deep (30×120 s + 5×900 s):** baseline C1 and C2 both delivered **218 messages in 120 s** (30/30 censored each) and **1,634 messages in 15 minutes** (5/5 censored ≥899.4 s each) — even after 300 s token expiry. HTTP revocation median **0.01 s**.
- **Mitigations:** close-on-revoke (C1/C2, n=30) and per-message-check (C1, n=30) → **0 messages** (0.00 s); periodic 5 s (C1, n=10) → **6 messages** (2.21 s).
- **Four-system replication (10×30 s each):** A 54 / B 55 / C 55 / D 55 baseline messages, 0 in every mitigation cell.

## Reading guide — where every file is and what it is

| Path (from repo root) | What it contains / when to read it |
|---|---|
| `README.md` | This file: status, file map, reading guide, quick start |
| `.github/workflows/ci.yml` | CI jobs: pytest + compile-check, System A (JDK17), B/C (JDK17), D (JDK21) |
| **`graphs/`** | **Publication figures outside `testing/`:** `fig1..fig5.{pdf,png}` data plots from study CSVs + `fig6..fig10.mmd` plain Mermaid sources; guide & captions in `testing/docs/PAPER_DIAGRAMS.md` |
| `Nishant/`, `rajnish singh/`, `Katyayani /Papers/` | Teammates' paper corpus — **preserved untouched**; never stage their deletions |
| **`testing/README.md`** | Lab-specific quick start and pointers |
| **`testing/docs/LAB_MANUAL.md`** | **PRIMARY:** chronological Steps 1–53; §1 background, §2 step log, §3 snapshot, §4 repo map, §5 environment, §6 step template, §7 checklist, §8 findings F1–F11, §9 Mermaid diagrams, §10 paper-writer map |
| `testing/docs/FINAL_RESULTS_28DEC.md` | Verified statistical evidence table (scoped + deep + replication), reporting discipline, completeness/exclusions |
| `testing/docs/PAPER_DRAFT.md` | Manuscript draft (Abstract → References) using verified measured numbers only |
| `testing/docs/INDEPENDENT_AUDIT_28DEC.md` | 7-role audit (execution, design, statistics, reproducibility, literature, documentation, skeptical reviewer) |
| `testing/docs/LITERATURE_SEARCH_LOG.md` | Verified primary standards (RFC 9449 etc.) + `[UNVERIFIED — DO NOT CITE]` claims + search log |
| `testing/docs/LITERATURE_VERIFY.md` | Earlier unverified-reference checklist (superseded by LITERATURE_SEARCH_LOG.md) |
| `testing/docs/SYSTEM_FACTS.md` | Phase-0 system facts sheet + Systems B/C/D technical notes |
| `testing/docs/ENVIRONMENT_EXPLAINED.md` | Plain-English environment setup: venv, Maven, Docker, ports, env vars |
| `testing/docs/CHAT_ANALYSIS.md` | Analysis of source chat `api auth research.json` (transcript kept local-only) |
| `testing/DECISIONS.md` | 12 technical decisions (①–⑫): Design A/B, raw WS, denylist, TTL note (300 s measured), caps, modes, four-system portfolio |
| `testing/VERIFY.md` | 5 make-or-break unknowns, literature + team blockers (supervisor written confirmation still open) |
| `testing/reports/run-notes.md` | Chronological run log, 27 Dec gate = YES, data exclusions, definition of ready |
| `testing/environment/manifest.json`, `fairness-manifest.json`, `capture_env.py` | Host/tool versions; per-study fairness manifest (commit, TTL 300 s, rate, denylist, system pins); generator |
| `testing/config/c1-bearer.example.yaml`, `c2-dpop.example.yaml` | Example C1/C2 configs — only `DPOP_ENABLED` differs |
| `testing/docker-compose.yml` | Pinned Keycloak 26.0.1 (`KC_FEATURES=dpop`, issuer `http://keycloak:8080`), Postgres, System A app; `extra_hosts` host-gateway for Linux+Windows |
| `testing/app/` | **System A** (core study): Spring Boot 3.3.5 raw WS `/ws`, `DpopProofFilter`, `jti` denylist, `SocketRegistry`, four WS modes |
| `testing/adopted/` | **System B** callicoder STOMP `@2b708dd` patch overlay + `CANDIDATE_MATRIX.md` (12+ repos screened), `fetch_upstream.ps1`, `apply_patch.ps1` (no vendoring — no upstream LICENSE) |
| `testing/adopted/system-c/` | **System C** gaofangyu raw WS `@157c19e` (MIT vendored, JDK17, H2, lab patch; `ATTRIBUTION.md`) |
| `testing/adopted/system-d/` | **System D** buildswitharpit STOMP `@41cac1a` (MIT vendored, JDK21, jti denylist patch; `ATTRIBUTION.md`) |
| `testing/client/` | Python DPoP lib (`dpop_client.py`), shared helpers/CSV schema (`lab_common.py`), `scripts/` experiment runners, `tests/` (9 pytest) |
| `testing/scripts/` | `analyze_results.py` (Wilson, Kaplan–Meier, headline counts), `inspect_app.py`, `setup_keycloak.py`, `tc07_expired_token.py`, `restart_durability_probe.py`, `fairness_manifest.py`, `study_run_a.ps1`, `study_run_a.sh`, `study_deep_a.sh`, `study_replicate_bcd.sh`, `setup_local.ps1` |
| `testing/tools/lab_issuer.py` | Smoke-only issuer (any password) — **never** used for study numbers (B/C/D replication used it for `sub=username` lookup, disclosed) |
| **`testing/data/raw/`** | **29 study CSVs / 860 rows** (`study-*.csv`, `deep-*.csv` — paper data), `README.md` (data guide); `excluded-step40-500bug/`, `excluded-step41-dpopfalse/` (quarantined, preserved, zero rows used); `smoke-*.csv` gitignored local pilots |
| `testing/results/`, `testing/reports/`, `testing/results/tables`, `results/figures` | Tables/figures output folders + run-notes |

## Quick start (reproduce)
```powershell
# Windows:
cd testing\client; python -m venv .venv; .\.venv\Scripts\Activate.ps1
pip install -r requirements.txt; pytest tests/ -v        # 9 passed
cd ..\..; docker compose up -d                            # app :8080, Keycloak :8081, Postgres :5432
python testing\scripts\setup_keycloak.py                  # idempotent realm/client/users
python testing\client\scripts\valid_controls.py --config bearer
python testing\client\scripts\valid_controls.py --config dpop
```
Linux: `python3`, `bash testing/scripts/study_run_a.sh A2|A3A6`, `bash testing/scripts/study_deep_a.sh`, `bash testing/scripts/study_replicate_bcd.sh B|D`. Requires JDK 17 (`~/.local/jdk17`) for B/C and JDK 21 for D; System A builds via Docker Compose.

Analyze one CSV per cell (never mix caps/modes/systems in one analyzer invocation):
`python3 testing/scripts/analyze_results.py testing/data/raw/deep-e3-a-c1-long-900s.csv`

## Safety / ethics
Synthetic users/data only, lab-controlled services only; no real users or external systems. Never commit tokens, private keys, passwords, `.venv/`, or local chat transcript. Lab-only default secrets in compose/scripts are disclosed in `VERIFY.md`; not for production.

## Team
Ashish Kumar (JWT/C1 + measurements — confirmed 13 Dec 2026; "Angel" in source chat was an error) · Rajnish Singh (DPoP) · Katyayani Jaiswal (OAuth2/OIDC + Keycloak) · Nishant (attack scripts, session/cookie).
