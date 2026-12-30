# VERIFY — make-or-break unknowns (check before running / citing)

Nothing below may be cited in the paper until checked against the *actual*
version/source. Search tools were unavailable to the reviewing session; items
marked "earlier search" are **not** re-verified here.

| # | Unknown | Check (≤30 min) | If bad → fallback |
|---|---|---|---|
| 1 | Keycloak version supports DPoP? | Admin console → client → DPoP settings; release notes for *your exact version*. Search: `Keycloak DPoP support release notes <version>` | Minimal lab issuer in Spring adding `cnf.jkt` (~100 lines); document as limitation. Scaffold already assumes manual proof validation. |
| 2 | Spring Security version validates DPoP natively? | Earlier search found `docs.spring.io/spring-security/reference/servlet/oauth2/resource-server/dpop-tokens.html` + Spring Security 7 server-side DPoP (Oct 2026, InfoQ). Check *your* version's docs. | Manual filter — already scaffolded (`DpopProofFilter`). |
| 3 | Raw WS or STOMP? Where is auth? | `python scripts/inspect_app.py <app dir>` (grep: `WebSocketConfigurer\|@ServerEndpoint\|HandshakeInterceptor\|ChannelInterceptor\|registerStompEndpoints`) | STOMP ⇒ wire DPoP/denylist into `ChannelInterceptor`, not HTTP filter (DECISIONS ②). |
| 4 | Does logout actually revoke? | Logout, then immediately call protected endpoint with old token. Still 200 ⇒ no revocation. | Build/use the `jti` denylist (DECISIONS ③) — scaffolded. |
| 5 | CVE-2026-41707 details | **VERIFIED 30 Dec via NVD REST API** (`services.nvd.nist.gov/rest/json/cves/2.0?cveId=CVE-2026-41707`, vendor advisory `spring.io/security/cve-2026-41707`): auth bypass by capture-replay in Spring Security's `DPoPProofJwtDecoderFactory` jti cache (size-limited cache can be flooded to evict entries and replay valid proofs); CWE-294, CVSS 7.4; affects 6.5.0–6.5.11, 7.0.0–7.0.6, 7.1.0; fixed 6.5.12 / 7.0.6.1 / 7.1.0.1. **Our lab uses Spring Security 6.3.4 + manual `DpopProofFilter` → NOT affected; no exploit test needed.** | Cite only exact advisory facts as background motivation for cache sizing (future work), stating explicitly that our stack is outside the affected range; never generalise to "DPoP is broken". |

## Literature numbers — do not cite until primary source read
- **Lafarga Poyo "60%"**: earlier snippet said *"60% of the 1000 replay requests
  are accepted with HTTP 200"* — confirm token type, revocation definition,
  denominator, "distributed model" meaning, HTTP vs WS, from the thesis itself.
  See `docs/LITERATURE_VERIFY.md`.
- **Soni 8–9%** (13.86% at 1000 req): verified in earlier search snippet —
  still confirm baseline/system/metric from original before citing.
- Every blueprint §12.2 reference (Token Time Bomb NDSS 2026, IEEE SOSE 2026,
  FAPI CSF 2024, Mancinas 2026, ECMS 2026, Oct-2026 IETF draft, Janoky 2018)
  needs exact citation/DOI/status checked. Internet-Draft ≠ RFC.

## Team blockers (from blueprint §13/§21 — resolve in writing)
1. ~~Ownership conflict (Ashish vs "Angel")~~ **RESOLVED (13 Dec 2026): the user's name is
   Ashish Kumar. "Angel/Angel Tambi" in the source chat/blueprint line was the other AI's
   mishearing/hallucination — user confirmed this directly.** Ashish owns JWT/C1 + measurements
   (blueprint table). Still confirm the split in writing with the team/supervisor.
2. Supervisor: currently "still searching" — blocker.
3. Deadline 31 Dec 2026 (full paper): **confirmed by Ashish, 13 Dec 2026.** Get supervisor/team in writing.
4. Schedule conflict: blueprint starts 12–13 Dec, exams 3–24 Dec. Light work
   (inspection, install, script skeletons) during exams; heavy runs 25–31 Dec —
   or explicit team agreement otherwise.
5. Exact existing-app repo + commit (none found in `Downloads/` on 12 Dec 2026).
