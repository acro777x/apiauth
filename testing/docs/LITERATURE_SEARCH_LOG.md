# Literature verification & search log — 28 Dec 2026

Owner: Ashish Kumar. Rule (blueprint §0, §20): cite only sources verified against their
primary text. Every claim below is marked `[VERIFIED]` (primary read this session or in
lab tests) or `[UNVERIFIED — DO NOT CITE]`. Search queries and outcomes are logged honestly.

## A. Verified primary standards `[VERIFIED]`

| Ref | Exact citation | URL | Verified relevance |
|---|---|---|---|
| RFC 9449 | Fett, D., Campbell, B., Bradley, J., Lodderstedt, T., Jones, M., Waite, D. "OAuth 2.0 Demonstrating Proof of Possession (DPoP)", RFC 9449, IETF Standards Track, September 2023 | https://www.rfc-editor.org/rfc/rfc9449.html | §4.2 required proof claims (`typ=dpop+jwt`, asymmetric `alg`, public `jwk`, `jti`, `htm`, `htu` without query/fragment, `iat`, `ath`=base64url(SHA-256(access token))); §4.3 server checks incl. `iat` window, key binding, htu normalization; §6.1 `cnf.jkt` = RFC 7638 SHA-256 JWK thumbprint; §11.1 DPoP proof replay; §11.7 only method+URI covered (not body/headers); §2 DPoP is not a substitute for HTTPS and not client authentication |
| RFC 7638 | Jones, M., Sakimura, N. "JSON Web Key (JWK) Thumbprint", RFC 7638, Sept 2015, DOI 10.17487/RFC7638 | https://www.rfc-editor.org/info/rfc7638 | Canonical EC thumbprint used for `cnf.jkt` (implemented in `dpop_client.py` and server filters) |
| RFC 6750 | Jones, M., Hardt, D. "The OAuth 2.0 Authorization Framework: Bearer Token Usage", RFC 6750, Oct 2012, DOI 10.17487/RFC6750 | https://www.rfc-editor.org/info/rfc6750 | Bearer token = possession-based (C1 threat model) |
| RFC 6455 | Fette, I., Melnikov, A. "The WebSocket Protocol", RFC 6455, Dec 2011 | https://www.rfc-editor.org/rfc/rfc6455.html | HTTP Upgrade handshake then frame-based transport (no per-frame HTTP request) |
| RFC 7009 | Richer, J. "OAuth 2.0 Token Revocation", RFC 7009, Aug 2015 | https://www.rfc-editor.org/rfc/rfc7009.html | Revocation endpoint semantics; does not define WebSocket connection closure |
| RFC 8725 | Sheffer, Y., Hardt, D., Jones, M. "JSON Web Token Best Current Practices", BCP 225, RFC 8725, Feb 2020 | https://www.rfc-editor.org/info/rfc8725 | `typ` explicit typing (dpop+jwt), algorithm allowlists |
| RFC 8705 | Campbell, B., Bradley, J., Sakimura, N., Lodderstedt, T. "OAuth 2.0 Mutual-TLS Client Authentication and Certificate-Bound Access Tokens", RFC 8705, Feb 2020 | https://www.rfc-editor.org/info/rfc8705 | Alternative sender-constraining (out of scope; cited as background) |
| RFC 7515 / 7519 | JWS / JWT (Jones, Bradley, Sakimura, May 2015) | https://www.rfc-editor.org/info/rfc7515 , /info/rfc7519 | Signature/JWT claims foundation |
| OWASP | "WebSocket Security Cheat Sheet" | https://cheatsheetseries.owasp.org/cheatsheets/WebSocket_Security_Cheat_Sheet.html | Practitioner guidance on WS auth/session expiry/logout (background, not a measurement) |

RFC 9700 (OAuth 2.0 Security BCP) and RFC 9110 (HTTP Semantics, referenced by RFC 9449)
are stable primary references; exact authors/date can be confirmed on rfc-editor.org before
final bibliography formatting if cited.

## B. Verified operational facts `[VERIFIED — lab measurements, Steps 29–31 & 37]`

- Keycloak 26.0.1 (pinned image `quay.io/keycloak/keycloak:26.0.1` in `docker-compose.yml`)
  binds `cnf.jkt` on tokens **only when `KC_FEATURES=dpop` is enabled** (Step 31: without
  flag `cnf=None` and legitimate C2 rejected; with flag `cnf` present, C2 controls PASS).
  Feature is a Keycloak preview flag — disclose as such; do not claim general GA support.
- Spring Boot 3.3.5 resource server in this lab uses our manual RFC 9449 filter
  (`DpopProofFilter.java`), NOT Spring native DPoP; disclose honestly.

## C. Secondary claims — UNVERIFIED, DO NOT CITE `[UNVERIFIED]`

Research subagent verification could not complete (free-usage limit on subagents 27–28 Dec);
websearch quota was exhausted, so the following blueprint/chat numbers remain **unverified**
and MUST NOT appear in the paper until a primary source is read:

| Claim | Status | Action |
|---|---|---|
| Lafarga Poyo (2025) "60% of 1000 replay requests accepted with HTTP 200" | UNVERIFIED — unknown denominator/token type/revocation definition | Omit unless primary obtained |
| Soni (2024) "8–9% overhead (13.86% at 1000 requests)" | UNVERIFIED | Omit unless primary obtained |
| CVE-2026-41707 | **[VERIFIED — NOT APPLICABLE to this study]** NVD CVE record (published 2026-08-25, analysed 2026-09-24; source `security@vmware.com`, CWE-294, CVSS 7.4 High, vendor advisory `https://spring.io/security/cve-2026-41707`): *"Authentication Bypass by Capture-replay vulnerability in Spring Spring Security ... DPoPProofJwtDecoderFactory contains a cache-based replay attack vulnerability. The internal cache storing JWT ID claims has a strict size limit, allowing attackers to evict legitimate entries by flooding the server with dummy requests, then replay intercepted valid DPoP proofs."* Affected: Spring Security **7.1.0, 7.0.0–7.0.6, 6.5.0–6.5.11** (fixed in 6.5.12, 7.0.6.1, 7.1.0.1). Our System A uses Spring Security **6.3.4** (`mvn dependency:tree`, 30 Dec) and our own manual RFC 9449 `DpopProofFilter` + `JtiReplayCache` — **neither the affected version nor component is used**. | May cite ONLY as background motivation for why replay-cache capacity matters (with exact advisory facts and explicit statement that our stack is unaffected); never generalise to "DPoP is insecure" |
| "Token Time Bomb", NDSS 2026 (43 libraries) | UNVERIFIED exact citation | Cite only after primary PDF read (local corpus includes `Token Time Bomb_ Evaluating JWT Implementations for Vulnerability.pdf` — extract citation before use) |
| IEEE SOSE 2026, FAPI CSF 2024, Mancinas 2026, ECMS 2026, Janoky 2018, Oct-2026 IETF draft | UNVERIFIED | Omit or verify from local PDFs in Downloads before citing |
| "First ever measurement of WebSocket revocation survival" | UNSUPPORTED | Do not claim first; use bounded wording + this search log |

## D. Search log (queries actually run)

- 13 Dec 2026 (Chrome/Bing): `"Keycloak Account is not fully set up" invalid_grant` →
  found KC24+ requires first/last name (used to fix `setup_keycloak.py`, Step 29).
- 27–28 Dec 2026: literature verification subagent assigned, hit provider free-usage limit
  (no verified output). Manual primary verification of RFC 9449 via `rfc-editor.org` completed.
- 28 Dec 2026: this log created to prevent unsupported citations in the paper.

## E. Safe contribution framing (no novelty overclaim)

"To our knowledge, based on the sources verified in this study, no verified prior work
measures post-revocation protected-message delivery on an already-open WebSocket in a
bearer-JWT vs DPoP-bound Spring Boot application; we report exact delivered-message counts
under fixed-window revocation with four independent replication stacks and four mitigation
modes. We do not claim to be the first academic measurement without a completed systematic
literature search."
