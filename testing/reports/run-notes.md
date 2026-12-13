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
| 2026-12-13 | — | **Installs: system Maven + Docker Desktop** | `mvn -version` 3.9.11; `docker --version` 29.10.1, compose v5.8.1 | Maven: GitHub URL 404 -> archive.apache.org fallback, USER PATH set (new terminal needed). Docker: winget silent install 4.102.0 success (hash verified), daemon up, hello-world PASS. LAB_MANUAL Step 28. | n/a | machine state, not repo |
| 2026-12-13 | C1 / Docker stack (System A + Keycloak) | **SMOKE via Docker** | compose config 0; KEYCLOAK setup 201s; controls ALL PASS (TC-07 SKIP) | KC_HOSTNAME/issuer via host.docker.internal; KC26 fixes (first/last name, hard-coded aud scope mapper); preferred_username identity fix (sub=UUID bug). E1 docker smoke 5/5. System-maven build exit 0. Containers left running :8080/:8081/:5432. LAB_MANUAL Step 29. | smoke CSV gitignored | realm re-create: scripts/setup_keycloak.py |
| 2026-12-13 | C1+C2 / Docker KC | **TC-07 + E2 smoke + KC DPoP probe** | TC07 C1 PASS (exp+65s, skew found); TC07 C2 PASS after KC_FEATURES=dpop (cnf bound); controls C2 ALL PASS; E2 C1 5/5, C2 0/5 (n=5) | LAB_MANUAL Steps 30-31. scripts/tc07_expired_token.py. | smoke CSVs gitignored | KC 26.0.1 + dpop feature |
| 2026-12-13 | C1 / Docker | **Restart-durability probe** | revoke 401 -> compose restart app -> replay 200 | VERDICT denylist LOST on restart (in-memory). scripts/restart_durability_probe.py. LAB_MANUAL Step 32. | token file deleted after probe | — |
| 2026-12-13 | C1 / local jar | **Count metric + periodic mode + fairness manifest** | periodic smoke: last delivery 2.815s, count=7, server close 4401 proven in log (runner peek fixed after) | HEADLINE counts in all 4 E3 runners + analyzer; periodic-check mode System A; scripts/fairness_manifest.py -> environment/fairness-manifest.json. LAB_MANUAL Step 33. | smoke CSV gitignored | — |

## Definition of ready (before formal data collection)
TC-01/02 pass in C1 **and** C2 (real auth path) · TC-06/07 reject · denylist rejects revoked token on new HTTP ·
server-side revocation timestamp available · socket-close vs message-reject distinguishable ·
recipient-side delivery confirmed · C1/C2 same TTL/revocation/host/workload · secrets redacted.
