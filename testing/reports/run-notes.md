# Run notes & decision log

## Blockers (resolve in writing — VERIFY.md)
- [x] Name/ownership identity: user is **Ashish Kumar** (confirmed 13 Dec 2026). "Angel" in the
      source chat/blueprint was the other AI's error — removed from all our authored docs.
      Ashish = JWT/C1 baseline + measurements. Team/supervisor written confirmation still pending.
- [ ] Supervisor confirmed (blueprint: "still searching").
- [x] Deadline 31 Dec 2026 (full paper) — confirmed by Ashish 13 Dec 2026; supervisor/team in writing still pending.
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
| 2026-12-13 | C1+C2 / System B (adopted STOMP) | **SMOKE ONLY** replication | upstream build + A→B STOMP delivery PASS; patched build SUCCESS | Adopted callicoder@2b708dd + patch: baseline E3 survival censored ≥8.95s C1 / ≥8.98s C2 @10s cap (n=1 each, 18/18 post-revoke delivered, sender rewritten OK); per-message-check 0.0s rejected (n=1). Candidate search: 9 repos cloned/inspected + 2 subagent searches — no raw-WS candidate passes R1–R8 (see adopted/CANDIDATE_MATRIX.md). | smoke CSVs gitignored | upstream fetched pinned, patch-only in repo |
| 2026-12-13 | C1+C2 / System C (gaofangyu raw WS, MIT) | **SMOKE ONLY** | H2 swap build + acceptance PASS; patched build SUCCESS | C1 baseline 9.0s censored @10s (n=1); C2/DPoP baseline 8.978s censored (n=1); close-on-revoke 0.0s (n=1). Vendored patched at adopted/system-c/. | smoke CSVs gitignored | @157c19e |
| 2026-12-13 | C1 (Bearer) / System D (buildswitharpit STOMP, MIT) | **SMOKE ONLY** | patched build SUCCESS JDK21; upstream 45 tests pass (subagent-verified) | Baseline 8.999s censored @10s (n=1); per-message-check 0.0s rejected (n=1). No DPoP arm on D. Vendored patched at adopted/system-d/. LAB_MANUAL.md created by doc subagent (Steps 1-24) + Step 25 D-smoke appended same session. | smoke CSVs gitignored | @41cac1a |

## Definition of ready (before formal data collection)
TC-01/02 pass in C1 **and** C2 (real auth path) · TC-06/07 reject · denylist rejects revoked token on new HTTP ·
server-side revocation timestamp available · socket-close vs message-reject distinguishable ·
recipient-side delivery confirmed · C1/C2 same TTL/revocation/host/workload · secrets redacted.
