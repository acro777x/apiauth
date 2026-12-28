# The Zombie Token: WebSocket Revocation Survival After JWT Revocation — C1 Bearer vs C2 DPoP

**Author:** Ashish Kumar · **Status:** draft assembled 28 Dec 2026 from verified study CSVs
(all core study batches A1 + A2 + A3–A6 COMPLETE: 15 CSVs / 630 rows) · **Deadline:** 31 Dec 2026
**Evidence rule:** every number in this draft traces to `data/raw/study-*.csv` analyzed by
`scripts/analyze_results.py`; unverified literature claims are excluded (see
`docs/LITERATURE_SEARCH_LOG.md`). Do not insert A3–A6 or replication numbers until their
CSVs exist and are analyzed.

---

## Abstract (write last; current placeholder using ONLY verified A1/A2 numbers)

Bearer JWT access tokens are usable by anyone who holds them; DPoP (RFC 9449) sender-constrains
tokens to a client key and is recommended to resist token theft. However, OAuth/DPoP protects
individual HTTP requests, whereas a WebSocket carries frames over one established connection.
We measured both properties in one Spring Boot chat application under two configurations
differing only in DPoP enforcement (C1 bearer, C2 DPoP-bound), with Keycloak 26.0.1 as issuer
(measured access-token TTL 300 s) and an application-level `jti` denylist for revocation.
For stolen-token replay, C1 allowed **100/100** protected HTTP requests and **100/100** new
WebSocket handshakes to complete the protected action (95% Wilson CI 96.3–100.0% each), while
C2 rejected **100/100** token-only and **50/50** wrong-key HTTP replays and **100/100** new
WebSocket handshake replays (C2 0.0%, Wilson 0.0–3.7%). After revocation, new HTTP requests
were denied in a median **0.01 s** in both configs (n=30 each), yet already-open sockets kept
delivering protected messages to a distinct second user: C1 delivered a median of **54** (30 s
window, n=20) and **215** (120 s window, n=5) messages after revocation; C2 delivered **55** and
**218** respectively. All survival times were right-censored at the observation cap (Kaplan–Meier
median not reached). In the deep study (full blueprint denominators, n=30 per 120 s cell), C1 and C2 both
delivered a median **218 messages** in 120 s (30/30 right-censored each). A 15-minute
long-observation arm (n=5 per config) showed **1,634 messages** delivered after
revocation/token expiry in both configs (5/5 right-censored at ≥899.4 s). Three mitigations
were measured at the same scale: close-on-revoke (C1/C2, n=30 each) and per-message denylist
re-check (C1, n=30) reduced delivery to **0 messages** in all runs; periodic 5 s
revalidation (C1, n=10) bounded delivery to **6 messages** (survival 2.21 s). We conclude
that DPoP closes the admission/replay gap but does not by itself terminate or re-authorize
an established WebSocket; explicit socket lifecycle controls are required.

## 1. Introduction
- Bearer token theft/replay; DPoP sender-constraining (RFC 9449 §2).
- The WebSocket lifecycle gap: HTTP Upgrade authentication happens once; RFC 6455 frames are
  not new HTTP requests, so per-request DPoP checks do not automatically apply per frame.
- Two distinct research questions (never conflated): **RQ1** stolen-token replay on HTTP and
  new WS handshakes; **RQ2** post-revocation survival of an already-open socket.
- Contribution: same-app, same-host, same-TTL fair C1/C2 measurement; exact delivered-message
  counts (uncensored headline) alongside censored survival; four independent replication stacks
  (smoke + conditional study replication); four mitigation modes; reproducible scripts.

## 2. Background
- Bearer tokens (RFC 6750), JWT authentication (RFC 7519/7515/8725), OAuth2/OIDC, DPoP
  (RFC 9449: proof syntax §4.2, validation §4.3, `cnf.jkt` binding §6.1, replay §11.1,
  scope limitation §11.7), WebSocket handshake/frames (RFC 6455), revocation (RFC 7009),
  OWASP WebSocket Security Cheat Sheet.
- **No unverified citations**: the "60%", "8–9%", and CVE-2026-41707 claims are excluded
  (see LITERATURE_SEARCH_LOG.md). No "first ever" claim.

## 3. Threat model
- **RQ1 actor:** attacker with a copied genuine victim access token, no DPoP private key,
  no break of cryptography, no access to victim process.
- **RQ2 actor (DECISIONS ⑧):** the revoked user's own socket (logged-out or admin-revoked
  user continuing to send) — no attacker key or extra capability needed.
- Success = **protected action completed**: protected data returned (E1) or a unique message
  ID delivered to a **distinct second synthetic user's** socket (E2/E3), never HTTP 200 alone.

## 4. System design
- System A (core study): Spring Boot 3.3.5 / Java 17, raw WebSocket `/ws`, protected HTTP
  `GET /api/protected`, `POST /auth/logout` writing `{issuer}:{jti}` to an in-memory denylist,
  manual RFC 9449 `DpopProofFilter`, `SocketRegistry`, modes `baseline`, `close-on-revoke`,
  `per-message-check`, `periodic-check` (5 s).
- Keycloak 26.0.1 (`KC_FEATURES=dpop` preview flag required for `cnf.jkt` binding), issuer
  `http://keycloak:8080/realms/lab`, measured TTL **300 s**, audience `api-auth`.
- Fairness: C1 vs C2 differ ONLY in `DPOP_ENABLED`; same commit, host, TTL, denylist, workload,
  2 msg/s sender, cap lengths, and recipient-delivery check (`fairness-manifest.json`).
- Design A non-browser clients set handshake headers (browsers cannot); disclosed as limitation.
- `htu` convention = `http(s)://host/path` (DECISIONS ⑦, RFC 9449 §4.2 ambiguity for Upgrade).

## 5. Methodology
- Bucket-A controls TC-01/02/06/07 PASS in C1 and C2 before formal collection.
- E1/E2: 100 trials/cell, fresh/cached genuine tokens (cache only for non-revocation E1/E2),
  Wilson 95% CI. E4: 30 runs/cell, 100 ms poll resolution.
- E3: 2 msg/s (±0.5 s resolution), 30 s primary cap (n=20/config) + 120 s confirmatory
  (n=5/config), 10 baseline messages asserted 10/10 before revocation. **Headline** =
  exact post-revoke delivered-message COUNT in the fixed window; secondary = time to
  last delivery with right-censoring (`≥cap`) and Kaplan–Meier (`not reached` when >50% censored).
- Scope cuts (disclose): full 30×120 s grid, 900 s long arm, E5 load benchmark, E6 full
  proof-replay study, B/C DPoP arm reduced to pilot. Replication on adopted systems B/C/D
  is smoke/pilot (n=1–2, 10 s cap) unless the conditional 10×30 s study replication is run.

## 6. Results (verified study data, A1 + A2)

| Experiment | C1 bearer | C2 DPoP |
|---|---|---|
| E1 HTTP stolen-token replay | **100/100 (96.3–100.0%)** | **0/100 (0.0–3.7%)**; wrong-key 0/50 (0.0–7.1%) |
| E2 new WS handshake replay | **100/100 (96.3–100.0%)** | **0/100 (0.0–3.7%)** |
| E4 HTTP revocation delay (n=30) | median **0.01 s**, IQR [0.01, 0.02] | median **0.01 s**, IQR [0.00, 0.01] |
| E3 baseline 30 s (n=20) | **54 messages** [54,54]; 20/20 censored `≥29.2 s` | **55 messages** [55,55]; 20/20 censored `≥29.2 s` |
| E3 baseline 120 s (n=5) | **215 messages** [214,215]; 5/5 censored `≥119.4 s` | **218 messages** [218,218]; 5/5 censored `≥119.0 s` |
| E3 close-on-revoke 30 s (n=20) | **0 messages** [0,0]; 0.00 s (20/20 socket-closed) | **0 messages** [0,0]; 0.00 s (20/20 socket-closed) |
| E3 per-message-check 30 s (n=20) | **0 messages** [0,0]; 0.00 s (20/20 rejected) | — |
| E3 periodic-check 5 s, 30 s window (n=10) | **7 messages** [IQR 6,8]; survival median **2.76 s** [2.35, 3.18] (10/10 socket-closed) | — |

**Deep study (Step 53, full blueprint denominators, 120 s + 900 s caps):**

| Deep cell | C1 bearer | C2 DPoP |
|---|---|---|
| E3 30×120 s baseline | **218 messages** [218,218]; 30/30 censored `≥119.1 s` | **218 messages** [218,218; range 29,218]; 30/30 censored `≥119.0 s` |
| E3 5×900 s long arm | **1,634 messages** [1634,1635]; 5/5 censored `≥899.4 s` | **1,634 messages** [1634,1635]; 5/5 censored `≥899.4 s` |
| Close-on-revoke 30×120 s | **0 messages** (0.00 s, 30/30 socket-closed) | **0 messages** (0.00 s, 30/30 socket-closed) |
| Per-message-check 30×120 s | **0 messages** (0.00 s, 30/30 rejected) | — |
| Periodic-check 5 s, 10×120 s | **6 messages** [6,6]; survival median **2.21 s** | — |

Key reading: C2's Wilson interval for replay (0–3.7%) and C1's (96.3–100%) do not overlap;
post-revocation delivered counts in baseline C1 and C2 are nearly identical at both caps
(54 vs 55 at 30 s; 215 vs 218 at 120 s), and all baseline survival times are right-censored
(KM median not reached; report `≥29.2 s` / `≥119.4 s`, never exact). Mitigations reduce
delivered counts from 54 (30 s baseline) to 0 (close-on-revoke / per-message-check) or 7
(periodic 5 s revalidation), giving a measured security-vs-invasiveness design space.
Note: "0.00 s" denotes no post-revocation delivery observed at 2 msg/s resolution (±0.5 s),
not a physically timed zero.

## 7. Discussion
- DPoP authenticates admission (new requests), not the lifetime of an established socket;
  consistent with RFC 9449's HTTP-request scope (§4.2, §11.7) and RFC 6455's frame model.
- Mitigations (once A3–A6 complete): close-on-revoke, per-message-check, periodic-check
  bound the zombie window; trade-off = per-message lookup cost vs window length (cost not
  benchmarked at scale — disclose).
- Independent-stack replication (B/C/D): study-scale replication COMPLETE (Steps 49–51) —
  10×30 s baseline on each yielded 55 messages (10/10 censored ≥29.2 s; A = 54) and 10×30 s
  mitigation yielded 0 messages (0.00 s) on all four independent Spring Boot WebSocket
  architectures. Lab issuer `sub=username` used for B/C/D (disclosed in Limitations).

## 8. Limitations and threats to validity
1. Single replica, in-memory `jti` denylist: **revocation lost on app restart** (measured
   probe, LAB_MANUAL Step 32) — no distributed durability.
2. Issuer uses Keycloak 26.0.1 `KC_FEATURES=dpop` preview flag; resource server uses our
   manual RFC 9449 filter, not Spring native DPoP.
3. Non-browser Design A clients (browsers cannot set WS handshake headers); `htu` convention
   documented; C2 measured on HTTP Upgrade, not per STOMP frame.
4. Effective token expiry is `exp` + ~60 s Spring validator skew (TC-07 required exp+65 s);
   300 s TTL + skew exceeds the 120 s cap so survival is not expiry-driven.
5. Headline counts are window-specific (30 s vs 120 s must not be compared directly);
   survival times are censored; ±0.5 s resolution at 2 msg/s.
6. Scope cuts (Section 5); no load/throughput benchmark; no production generalization.
   B/C/D replication used lab issuer (`sub=username`) to match their handshake lookup;
   System A core comparison (RQ1/RQ2) used real Keycloak 26.0.1 throughout.
7. Literature systematic review incomplete; unverified secondary numbers omitted.
8. Supervisor and team written confirmation still pending (VERIFY.md).

## 9. Conclusion
The zombie gap is real and measurable, and DPoP alone does not close it. Closing it requires
binding revocation to the connection lifecycle (close-on-revoke, per-message, or periodic
revalidation), whose security/cost trade-off we quantify in A3–A6.

## 10. References
Verified primary standards only: RFC 9449, RFC 7638, RFC 6750, RFC 6455, RFC 7009,
RFC 8725, RFC 8705, RFC 7515, RFC 7519, OWASP WebSocket Security Cheat Sheet
(full citations in `docs/LITERATURE_SEARCH_LOG.md`).
