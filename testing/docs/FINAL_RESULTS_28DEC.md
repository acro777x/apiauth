# Final statistical analysis — 28 Dec 2026 (System A core study complete)

**Owner:** Ashish Kumar · **Data:** `data/raw/study-*.csv` (15 files, **630 rows**, zero
exclusions in the study set; all quarantined `excluded-step40/41` CSVs excluded and preserved)
**Analyzer:** `scripts/analyze_results.py` (one CSV per cell; Wilson 95% CI; Kaplan–Meier;
headline delivered-after-revoke count). Conditions: Keycloak 26.0.1, `KC_FEATURES=dpop`,
measured TTL 300 s (+~60 s Spring validator skew), 2 msg/s (±0.5 s), distinct recipient
delivery, controls TC-01/02/06/07 PASS in C1 and C2 (Steps 29–31).

## Evidence table (study-scale, System A)

| Cell | n | Result | Denominator / status |
|---|---:|---|---|
| E1 C1 HTTP stolen-token replay | 100 | **100.0%** (95% Wilson 96.3–100.0%) | 100/100 protected data returned |
| E1 C2 HTTP token-only replay | 100 | **0.0%** (0.0–3.7%) | 0/100 |
| E1 C2 HTTP wrong-key proof | 50 | **0.0%** (0.0–7.1%) | 0/50 |
| E2 C1 new WS handshake replay | 100 | **100.0%** (96.3–100.0%) | 100/100 delivered to recipient |
| E2 C2 new WS handshake replay | 100 | **0.0%** (0.0–3.7%) | 0/100 |
| E4 C1 HTTP revocation delay | 30 | median **0.01 s**, IQR [0.01,0.02], range [0.01,0.04] | 30/30 401, 100 ms poll |
| E4 C2 HTTP revocation delay | 30 | median **0.01 s**, IQR [0.00,0.01], range [0.00,0.01] | 30/30 401, 100 ms poll |
| E3 C1 baseline 30 s | 20 | **54 messages** [IQR 54,54; range 54,54]; 20/20 censored `≥29.2 s`, KM median not reached | 10/10 baseline asserted every run |
| E3 C2 baseline 30 s | 20 | **55 messages** [55,55]; 20/20 censored `≥29.2 s`, KM median not reached | 10/10 baseline asserted |
| E3 C1 baseline 120 s | 5 | **215 messages** [214,215]; 5/5 censored `≥119.4 s`, KM median not reached | confirmatory arm |
| E3 C2 baseline 120 s | 5 | **218 messages** [218,218]; 5/5 censored `≥119.0 s`, KM median not reached | confirmatory arm |
| E3 C1 close-on-revoke 30 s | 20 | **0 messages** [0,0]; 0.00 s, 20/20 socket-closed, KM median 0.00 s | uncensored |
| E3 C2 close-on-revoke 30 s | 20 | **0 messages** [0,0]; 0.00 s, 20/20 socket-closed, KM median 0.00 s | uncensored |
| E3 C1 per-message-check 30 s | 20 | **0 messages** [0,0]; 0.00 s, 20/20 rejected-per-message, KM median 0.00 s | uncensored |
| E3 C1 periodic-check 5 s (30 s window) | 10 | **7 messages** [IQR 6,8; range 6,8]; survival median **2.76 s** [IQR 2.35,3.18; 2.21–3.32], KM median 2.76 s, 10/10 socket-closed | uncensored, bounded ≤5 s + tick |

## Deep study (Step 53, 28 Dec) — full blueprint denominators + 15-min long arm

| Deep cell | n | Result |
|---|---:|---|
| E3 C1 baseline 30×120 s | 30 | **218 messages** [218,218]; 30/30 censored `≥119.1 s`, KM not reached |
| E3 C2 baseline 30×120 s | 30 | **218 messages** [IQR 218,218; range 29,218]; 30/30 censored `≥119.0 s`, KM not reached (trial 6 transient client stall retained) |
| E3 C1 long arm 5×900 s | 5 | **1,634 messages** [1634,1635]; 5/5 censored `≥899.4 s` (~15 min), KM not reached |
| E3 C2 long arm 5×900 s | 5 | **1,634 messages** [1634,1635]; 5/5 censored `≥899.4 s`, KM not reached |
| Close-on-revoke C1 / C2 30×120 s | 30+30 | **0 messages** (0.00 s, 30/30 socket-closed each) |
| Per-message-check C1 30×120 s | 30 | **0 messages** (0.00 s, 30/30 rejected) |
| Periodic-check 5 s C1 10×120 s | 10 | **6 messages** [6,6], survival median **2.21 s** [2.21,2.21], 10/10 socket-closed |

**Decisive long-arm finding:** tokens expire at 300 s (+~60 s Spring validator skew), yet
both C1 and C2 sockets continued delivering protected messages for the full 900 s
(15 minutes) observation window — **1,634 messages after revocation/expiry**, all
right-censored. Neither DPoP binding nor JWT expiry reached the established connection.

## Findings (evidence-based)

1. **RQ1 (admission/replay):** C1 bearer accepted 100/100 stolen-token replays on both HTTP
   and new WebSocket handshake; C2 DPoP rejected 100/100 on both (and 50/50 wrong-key HTTP).
   Wilson intervals do not overlap. DPoP sender-constrains new requests as specified in
   RFC 9449 §2/§4.3/§6.1.
2. **RQ2 (open-connection revocation):** HTTP revocation is fast (median 0.01 s), but baseline
   sockets in BOTH configs kept delivering protected messages past 30 s and 120 s caps
   (C1 54/215, C2 55/218). All baseline survival times are right-censored; no exact lifetime
   or KM median is claimed. DPoP does not close the zombie gap.
3. **Mitigations:** close-on-revoke (C1+C2) and per-message-check (C1) reduced delivery to
   0 messages in every run (below the 0.5 s measurement resolution — do not claim a timed
   zero). Periodic 5 s revalidation bounded delivery to a median 7 messages (2.76 s), giving
   a tunable window-vs-invasiveness point.
4. **Replication (study scale, 28 Dec, Steps 49–51):** Systems B (callicoder STOMP @2b708dd),
   C (gaofangyu raw WS @157c19e), D (buildswitharpit STOMP @41cac1a) each ran **10 runs × 30 s**
   baseline + **10 runs × 30 s** mitigation (lab issuer `sub=username` for B/C/D, disclosed):
   baseline **55 messages (all censored ≥29.2 s)** on B, C, D (A = 54), mitigation **0 messages
   (0.00 s)** on all four stacks. The zombie gap and its mitigation now replicate at study
   scale across four independent Spring Boot WebSocket architectures, not just smoke.
   Deep 30×120 s + 900 s long-arm study on System A in progress (Step 52).

## Reporting discipline
- Censored survival as `≥29.2 s` / `≥119.4 s` (never exact); KM median "not reached" when
  >50% censored.
- Headline counts tied to exact window + rate ("54 messages in 30 s at 2 msg/s").
- 0.00 s mitigation = no post-revocation delivery at ±0.5 s resolution.
- No statistical significance tests beyond non-overlapping Wilson CIs / descriptive counts;
  no "first ever"; no unverified citations; no production generalization.

## Completeness / exclusions
- 15 scoped study CSVs (630 rows) + 8 deep study CSVs (170 rows) + 8 replication CSVs
  (80 rows) = **31 study CSVs / 880 rows**, unique trial IDs, zero secret strings,
  zero exclusions (trial 6 C2 deep baseline's transient stall retained with note).
- Quarantined (preserved, NEVER used): `excluded-step40-500bug/` (150 rows, Linux JWKS DNS
  failure), `excluded-step41-dpopfalse/` (~283 rows, stale `DPOP_ENABLED=false` container).
