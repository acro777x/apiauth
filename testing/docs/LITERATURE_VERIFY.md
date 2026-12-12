# Literature verification log — nothing here is cited until the primary source is read

Blueprint §12.2 references. Status must move `[VERIFY]` → `[VERIFIED: authors, year, venue, DOI/URL, exact page]` only after reading the original. Keep a search log (date, DB, exact query, hits, exclusions) — a "first ever" claim needs it.

| Reference | Claim it would support | Status |
|---|---|---|
| RFC 9449 (DPoP) | Proof format/validation/replay | `[STANDARD]` https://www.rfc-editor.org/rfc/rfc9449.html |
| RFC 6750 / 6455 / 7009 / 9700 / 8725 / 7515 / 8705 | Bearer / WS / revocation / BCP / JWT BCP / JWS / mTLS background | `[STANDARD]` URLs in blueprint §12.1 |
| OWASP WS Cheat Sheet | WS auth/session/logout guidance | `[STANDARD]` cheatsheetseries.owasp.org |
| Token Time Bomb, NDSS 2026 | JWT implementation vulns | `[VERIFY]` full cite + counts + scope |
| IEEE SOSE 2026 microservices tradeoffs | JWT/session performance precedent | `[VERIFY]` does it study DPoP/WS revocation at all? |
| FAPI 2.0 formal analysis, IEEE CSF 2024 | Formal sender-constraining | `[VERIFY]` formal ≠ empirical; don't conflate |
| Soni 2024 — "8–9%" (13.86% @1000 req) | DPoP overhead precedent | `[VERIFY]` earlier snippet seen; confirm metric/baseline/system from original |
| Lafarga Poyo 2025 — "60%" | Post-revocation replay precedent | `[VERIFY]` earlier snippet: "60% of the 1000 replay requests accepted (HTTP 200)". Confirm: token type, revocation definition, denominator, HTTP vs WS, "distributed model" meaning, propagation delay. **Do not quote 60% until read.** |
| Mancinas 2026 / ECMS 2026 | Operational/component studies | `[VERIFY]` identify exact papers + claims |
| IETF draft DPoP-bound JWT grants (Oct 2026) | Emerging protocol | `[VERIFY]` name/version/status — draft ≠ RFC |
| CVE-2026-41707 | DPoP proof-replay/cache issue (Spring Security?) | `[VERIFY]` authoritative advisory, affected versions, preconditions, fix. Never generalise to "DPoP broken" |
| Janoky et al. 2018 | JWT revocation mechanisms | `[VERIFY]` exact title/DOI not yet identified |

Suggested queries (from blueprint §12.2): `"DPoP" AND WebSocket`, `"WebSocket" AND token revocation`,
`"JWT" AND revocation AND measurement`, `"DPoP" AND replay cache AND jti`, `"logout" AND "WebSocket" AND session`.
Databases: Google Scholar, IEEE Xplore, ACM DL, USENIX, NDSS, IETF datatracker, NVD/vendor advisories, Crossref.
