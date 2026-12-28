# Independent inline audit — 28 Dec 2026

Subagent audit roles hit the OpenCode free-usage limit on 27–28 Dec; the orchestrator
performed the seven audit roles inline against primary files and actual measurements.
No audit finding is fabricated; each cites primary evidence.

## 1. Research Execution Auditor
- A1 C1 baseline: **complete** — `study-e1-c1.csv` 100, `study-e2-c1.csv` 100,
  `study-e4-c1.csv` 30, `study-e3-a-c1-baseline-30s.csv` 20, `study-e3-a-c1-baseline-120s.csv` 5.
- Audited CSVs: unique trial IDs ✓, zero raw token/key/secret strings ✓,
  `protected_action_completed` consistent with HTTP status/delivery ✓,
  `baseline_delivered=10/10` on all 25 E3 rows ✓, unique `revocation_event_id` per run ✓.
- A2 contamination caught (Step 41): stale `DPOP_ENABLED=false` container produced
  100/100 "C2" replays; 5 CSVs quarantined in `excluded-step41-dpopfalse/`, zero rows used.
  Clean A2 rerun verified `VERIFIED_ENV=DPOP_ENABLED=true` before trials.

## 2. Experimental Design Auditor
- C1/C2 fairness: `docker-compose.yml` differs ONLY in `DPOP_ENABLED` (default false;
  C2 sets true); same app commit, host, workload, 2 msg/s rate, 100 ms E4 poll,
  30 s / 120 s caps, receiver-side delivery check.
- TTL correction: measured Keycloak `exp-iat=300 s` (Step 37 & 40 re-verified), NOT the
  30 min in DECISIONS ④; 300 s + ~60 s Spring skew > 120 s cap, so survival is not expiry.
  Disclosed in DECISIONS ④, fairness manifest, §10 Methodology.
- Controls: TC-01/02/06/07 PASS in C1+C2 (Steps 29–31; TC-07 via `tc07_expired_token.py`
  past exp+65 s skew). `valid_controls.py` still prints TC-07 SKIP unless
  `LAB_EXPIRED_TOKEN` set — documented; tc07 script is the evidence.
- Confounder risk found & fixed: silent Compose env inheritance (Step 41); hard container
  env gate added (`scripts/study_run_a.sh`).
- Token caching (`cache_tokens=True`) enabled ONLY in E1/E2 (no revocation); E3/E4 still
  fetch fresh tokens; `requests.Session()` keep-alive does not alter decisions.

## 3. Literature Verification Researcher
- Subagent blocked by provider quota. Inline primary verification of RFC 9449 completed
  (Fett et al., Sept 2023, Standards Track, §4.2/§4.3/§6.1/§11.1/§11.7) + stable RFCs
  6750/6455/7009/8725/8705/7515/7519/7638 + OWASP WS Cheat Sheet.
- `docs/LITERATURE_SEARCH_LOG.md` written: `[VERIFIED]` vs `[UNVERIFIED — DO NOT CITE]`.
  Lafarga Poyo "60%", Soni "8–9%", CVE-2026-41707, NDSS/SOSE/CSF claims remain UNVERIFIED
  and are excluded from the paper. No "first ever" claim.

## 4. Statistical Analysis Auditor
- `wilson()` verified against pytest known values (9/9 pass); 100/100 → 96.3–100.0%,
  0/100 → 0.0–3.7%; `km_median()` handles right-censoring via product-limit.
- E3 cell-aware grouping by `(configuration, test_case_id, cap)` prevents mixing 30 s /
  120 s / modes; analyzer invoked one CSV per cell.
- Censored reporting rule verified: `≥29.2 s` / `≥119.4 s`; KM median "not reached"
  when all runs censored; headline delivered count exact and uncensored (54 @30 s,
  215 @120 s on A-C1).

## 5. Implementation and Reproducibility Auditor
- `scripts/study_run_a.sh` (Linux) + `scripts/study_run_a.ps1` (Windows) provide repeatable
  sequential batches with hard env verification; `fairness_manifest.py` logs commit, host,
  TTL 300 s, rate/cap, denylist config, system pins.
- Lab-only default secrets exist in compose/setup scripts (`admin-dev-only`, `lab-secret`,
  `labpass123`); synthetic lab environment only, stated in README/VERIFY — never production.
- No accidental data corruption: raw CSVs appended per run, failures quarantined to
  `excluded-*` folders, never deleted.

## 6. Research Documentation Agent
- `docs/LAB_MANUAL.md` is the single document (Steps 1–41 + §§8 findings F1–F11,
  §9 six Mermaid diagrams, §10 paper-writer map). Each step has what/files/commands/
  results/errors/fixes/exclusions/why. §3 snapshot, §7 checklist, run-notes updated.

## 7. Independent Skeptical Reviewer (falsification attempt)
| Objection | Evidence / verdict |
|---|---|
| Could survival be an implementation bug (echo/self-delivery)? | Recipient is a distinct synthetic user (`recipient`); server `WebSocketSession.sendMessage` targets `to` only; self-delivery excluded in `ChatWebSocketHandler`; `baseline_delivered=10/10` asserted before revocation. Not refuted. |
| Could token expiry (300 s + 60 s skew) explain survival? | No: E3 cap 30 s / 120 s is far below 300 s + 60 s; controls TC-07 PASS past exp+65 s. |
| Could different config settings explain C1 vs C2? | Step 41 proved this risk was real once (stale `DPOP_ENABLED=false`), now gated by `VERIFIED_APP_ENV` before every batch. A1 ran C1 (`false`), clean A2 runs C2 (`true`). |
| Is recipient-delivery genuine? | Yes: delivered flag only set on a message ID received by the second socket in `delivered_at`. |
| Are sample sizes sufficient? | RQ1 n=100/cell with Wilson CIs; RQ2 n=20×30 s + n=5×120 s per config (counts, censored time); conditional B/C replication n=10. Sufficient for bounded claims, NOT for precise medians or production generalization — disclose. |
| Are conclusions stronger than evidence? | Must avoid "DPoP prevents all replay", "first ever", "60%", "8–9%", CVE claims, exact survival times from censored runs, and mitigation latency cost (E5 dropped). Paper-safe wording in §8 and LITERATURE_SEARCH_LOG.md. |

## Remaining uncertainties
- B/C replication and mitigation cells (A3–A6) pending at audit time.
- Literature systematic search incomplete (quota); novelty claim bounded accordingly.
- Supervisor written confirmation still pending (VERIFY.md).
