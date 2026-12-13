# Attribution — System D

Upstream: **buildswitharpit/realtime-chat-app** @ `41cac1a` (MIT License — see
`LICENSE` in this folder, © 2026 Arpit Kumar). Vendored under MIT terms with the
laboratory modifications below. Upstream `src/test` (45 tests, all passing at
upstream HEAD per subagent verification on JDK 21) is not vendored; build the lab
copy with `-Dmaven.test.skip=true`.

## Laboratory modifications (our patch)
1. **Access tokens get a `jti`:** `JwtService.generateAccessToken` adds random UUID id;
   `UserPrincipal` record gains `jti` component filled from `claims.getId()`
   (only construction site was `JwtService.parseAndValidate`).
2. **`lab/LabDenylist`** — jti denylist (same semantics as A/B/C).
3. **`lab/LabApiController`** — `POST /lab/logout`: denylists caller's access-token jti,
   returns server-side `revocation_timestamp_utc` (upstream logout revokes only refresh token).
4. **`StompAuthChannelInterceptor`** — CONNECT rejects denylisted jti (all modes);
   SEND/SUBSCRIBE room frames re-check denylist in mitigated modes
   (`per-message-check` / `close-on-revoke` = reject-at-next-frame STOMP analogue).
   Original 2-arg constructor kept (denylist checks null-safe) for upstream tests.
5. **`application.yml`** — `app.ws.mode=${WS_MODE:baseline}` under existing `app:` block.
No DPoP arm on System D (documented limitation): D replicates the revocation gap
on an HS256 Bearer-token stack with proper CONNECT auth + membership checks.
