# Attribution — System C

Upstream: **gaofangyu98-spec/Java_chatroom** @ `157c19e`
(Spring Boot 3.5.8 raw-WebSocket chatroom, MIT License — see `LICENSE` in this folder,
© authors of upstream). Vendored under MIT terms with modifications listed below.
Browser UI static assets (html/css/js/images) are NOT vendored (experiments use
REST + WebSocket APIs directly); upstream `db.sql` seed script replaced by `schema.sql`.

## Laboratory modifications (our patch, on top of upstream)
1. **Persistence MySQL → H2:** `pom.xml` mysql-connector-j → com.h2database:h2 (runtime);
   new `src/main/resources/application.yml` (H2 MODE=MySQL, sql.init always) + `schema.sql`
   (tables only, from upstream db.sql). MyBatis mapper XMLs: table `user` → `users`
   (USER is reserved in H2) in User/Friend/Message/MessageSession mappers.
2. **Lab auth layer (`.../lab/` package, ours):** `LabDenylist` (jti denylist),
   `JtiReplayCache`, `LabDpopValidator` (RFC 9449 checks identical to Systems A/B),
   `LabJwtConfig` (JwtDecoder from `JWT_ISSUER`), `LabJwtHandshakeInterceptor`
   (Bearer/DPoP header at WS upgrade; binds DB user by token subject into session
   attribute `user` that upstream handler already expects; no-header = upstream
   HttpSession flow unchanged), `LabSecurityConfig` (permitAll chain so the
   oauth2 starter does not lock out upstream session flow),
   `LabApiController` (`GET /api/protected`, `POST /auth/logout` with jti denylist +
   close-on-revoke via upstream `OnlineUserManager`).
3. **Guard in upstream handler:** `WebSocketAPI.handleTextMessage` — mitigated modes
   check denylist (lab_jti/lab_issuer attributes) and close with 4401. Baseline = upstream.
4. **`WebSocketConfig`:** registers lab handshake interceptor after HttpSession one.
5. **`application.yml`:** `app.jwt.issuer-uri=${JWT_ISSUER:}`, `app.ws.mode`, `app.dpop.*`.

Known upstream quirks (kept, documented): duo-session creation returns `sessionId:0`
(linking rows use 0; upstream client works the same way); single-device login
(OnlineUserManager rejects second socket per user).
