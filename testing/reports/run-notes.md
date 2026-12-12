# Run notes & decision log

## Blockers (resolve in writing — VERIFY.md)
- [ ] Ownership: Ashish (blueprint table) vs Angel+Nishant (blueprint later text) for C1/measurements.
- [ ] Supervisor confirmed (blueprint: "still searching").
- [ ] Deadline 31 Dec 2026 confirmed in writing.
- [ ] Exam-period schedule agreed (light work 3–24 Dec; heavy execution 25–31 Dec, or explicit alternative).

## Gates
- **27 Dec 2026 — Fallback gate (DECISIONS ⑩):** C2 genuinely validating proofs?
  - YES → continue C1 vs C2 (E1–E4 core; E5/E6 stretch).
  - NO → Fallback A: bearer-only paper (C1 + close-on-revoke + per-message-check). Fallback B: review + C1 case study.

## Run log
| Date (UTC) | Config | Experiment | Runs/trials | Outcome summary | Exclusions + reason | Manifest/commit |
|---|---|---|---|---|---|---|
| 2026-12-12 | — | scaffold + client unit tests | 6 pytest | DPoP client lib tests pass; no server run yet | n/a | see environment/manifest.json |
| 2026-12-13 | C1+C2 | **SMOKE ONLY** (lab issuer, tiny n — NOT paper data) | pytest 9/9; `mvn package` BUILD SUCCESS | Controls TC-01/02/06 PASS in C1 and C2 (TC-07 SKIP, needs expired token). E1 stolen bearer 5/5 succeeded; C2 token-only 0/5 blocked. E6 proof replay w/ cache 0/3. E4 delay ~0.03s C1 (n=3), ~0.01s C2 (n=2). E3 baseline: survival censored ≥~9s at 10s cap in BOTH C1 (n=2) and C2 (n=1); close-on-revoke: 0.0s, socket closed (n=1). Smoke CSVs gitignored (`data/raw/smoke-*.csv`). | 3 early C2 rows from DER-bug run excluded from summaries (valid-request 500s, fixed) | issuer=tools/lab_issuer.py (smoke only) |

## Definition of ready (before formal data collection)
TC-01/02 pass in C1 **and** C2 (real auth path) · TC-06/07 reject · denylist rejects revoked token on new HTTP ·
server-side revocation timestamp available · socket-close vs message-reject distinguishable ·
recipient-side delivery confirmed · C1/C2 same TTL/revocation/host/workload · secrets redacted.
