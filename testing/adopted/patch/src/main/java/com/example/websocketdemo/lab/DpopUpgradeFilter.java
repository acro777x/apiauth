package com.example.websocketdemo.lab;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPublicKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

/**
 * Manual RFC 9449 DPoP validation for the ADOPTED (STOMP) system, on HTTP requests
 * (protected API, logout, and the raw STOMP upgrade GET /ws-raw).
 * Same checks as the internal raw-WS system: typ, ES256 allowlist, public jwk only,
 * signature, htm, htu (http scheme, DECISIONS ⑦), iat window, ath, cnf.jkt, jti cache.
 * STOMP CONNECT-frame identity/denylist is handled separately in StompAuthInterceptor;
 * the proof itself is presented on the HTTP upgrade by non-browser clients.
 */
@Component
@ConditionalOnProperty(prefix = "app.dpop", name = "enabled", havingValue = "true")
public class DpopUpgradeFilter extends OncePerRequestFilter {

    private final JtiReplayCache replayCache;
    private final long windowSeconds;

    public DpopUpgradeFilter(JtiReplayCache replayCache,
                             @Value("${app.dpop.proof-window-seconds:300}") long windowSeconds) {
        this.replayCache = replayCache;
        this.windowSeconds = windowSeconds;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.startsWith("/api/") || path.startsWith("/auth/")
                || path.equals("/ws-raw") || path.startsWith("/ws-raw/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        try {
            validate(req);
            chain.doFilter(req, res);
        } catch (IllegalArgumentException e) {
            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            res.getWriter().write("{\"error\":\"invalid_dpop_proof\",\"reason\":\"" + e.getMessage() + "\"}");
        } catch (Exception e) {
            System.err.println("DPOP_VERIFY_ERROR " + e.getClass().getName() + ": " + e.getMessage());
            e.printStackTrace();
            res.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            res.getWriter().write("{\"error\":\"dpop_proof_verification_failed\"}");
        }
    }

    private void validate(HttpServletRequest req) throws Exception {
        String auth = req.getHeader("Authorization");
        if (auth == null || !auth.startsWith("DPoP ")) throw new IllegalArgumentException("missing_dpop_scheme");
        String accessToken = auth.substring("DPoP ".length()).trim();
        String proof = req.getHeader("DPoP");
        if (proof == null || proof.isBlank()) throw new IllegalArgumentException("missing_proof");

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken)) {
            throw new IllegalArgumentException("access_token_not_validated_upstream");
        }
        Jwt jwt = ((JwtAuthenticationToken) authentication).getToken();
        Map<String, Object> cnf = jwt.getClaimAsMap("cnf");
        if (cnf == null || cnf.get("jkt") == null) throw new IllegalArgumentException("token_not_dpop_bound");
        String expectedJkt = String.valueOf(cnf.get("jkt"));

        SignedJWT signed = SignedJWT.parse(proof);
        if (!"dpop+jwt".equals(signed.getHeader().toJSONObject().get("typ"))) throw new IllegalArgumentException("bad_typ");
        if (!"ES256".equals(signed.getHeader().toJSONObject().get("alg"))) throw new IllegalArgumentException("alg_not_allowed");

        @SuppressWarnings("unchecked")
        Map<String, Object> jwk = (Map<String, Object>) signed.getHeader().toJSONObject().get("jwk");
        if (jwk == null || jwk.containsKey("d") || jwk.containsKey("k")) throw new IllegalArgumentException("bad_jwk");
        if (!"EC".equals(jwk.get("kty")) || !"P-256".equals(jwk.get("crv"))) throw new IllegalArgumentException("unsupported_key");

        String jkt = thumbprintEc(jwk.get("crv").toString(), jwk.get("x").toString(), jwk.get("y").toString());
        if (!expectedJkt.equals(jkt)) throw new IllegalArgumentException("jkt_mismatch");

        JWTClaimsSet claims = signed.getJWTClaimsSet();
        if (claims.getStringClaim("htm") == null || !claims.getStringClaim("htm").equalsIgnoreCase(req.getMethod()))
            throw new IllegalArgumentException("htm_mismatch");
        String proofHtu = claims.getStringClaim("htu");
        if (proofHtu == null || !normaliseHtu(proofHtu).equals(normaliseHtu(req)))
            throw new IllegalArgumentException("htu_mismatch");

        Object iatObj = claims.getClaim("iat");
        long iatEpoch = iatObj instanceof Number ? ((Number) iatObj).longValue()
                : iatObj instanceof Date ? ((Date) iatObj).toInstant().getEpochSecond() : -1L;
        if (iatEpoch < 0 || Math.abs(Instant.now().getEpochSecond() - iatEpoch) > windowSeconds)
            throw new IllegalArgumentException("iat_out_of_window");

        String expectedAth = b64url(MessageDigest.getInstance("SHA-256").digest(accessToken.getBytes(StandardCharsets.UTF_8)));
        if (!expectedAth.equals(claims.getStringClaim("ath"))) throw new IllegalArgumentException("ath_mismatch");

        if (!verifyEs256(signed, jwk)) throw new IllegalArgumentException("bad_signature");

        String jti = claims.getStringClaim("jti");
        if (jti == null || jti.isBlank()) throw new IllegalArgumentException("missing_jti");
        if (!replayCache.recordIfAbsent(jkt, jti)) throw new IllegalArgumentException("proof_replay");
    }

    private String normaliseHtu(HttpServletRequest req) {
        return normaliseHtu(req.getScheme() + "://" + req.getHeader("Host") + req.getRequestURI());
    }

    private String normaliseHtu(String htu) {
        String s = htu.split("[?#]")[0];
        if (s.startsWith("ws://")) s = "http://" + s.substring("ws://".length());
        else if (s.startsWith("wss://")) s = "https://" + s.substring("wss://".length());
        return s;
    }

    private String thumbprintEc(String crv, String x, String y) throws Exception {
        String json = "{\"crv\":\"" + crv + "\",\"kty\":\"EC\",\"x\":\"" + x + "\",\"y\":\"" + y + "\"}";
        return b64url(MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
    }

    private boolean verifyEs256(SignedJWT signed, Map<String, Object> jwk) throws Exception {
        byte[] x = Base64.getUrlDecoder().decode(jwk.get("x").toString() + padding(jwk.get("x").toString()));
        byte[] y = Base64.getUrlDecoder().decode(jwk.get("y").toString() + padding(jwk.get("y").toString()));
        AlgorithmParameters params = AlgorithmParameters.getInstance("EC");
        params.init(new ECGenParameterSpec("secp256r1"));
        ECParameterSpec spec = params.getParameterSpec(ECParameterSpec.class);
        PublicKey pub = java.security.KeyFactory.getInstance("EC").generatePublic(
                new ECPublicKeySpec(new ECPoint(new BigInteger(1, x), new BigInteger(1, y)), spec));
        if (!(pub instanceof ECPublicKey)) return false;
        String[] parts = signed.serialize().split("\\.");
        byte[] rawSig = Base64.getUrlDecoder().decode(parts[2] + padding(parts[2]));
        if (rawSig.length != 64) return false;
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(pub);
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        return verifier.verify(toDer(rawSig));
    }

    private byte[] toDer(byte[] raw) {
        java.io.ByteArrayOutputStream body = new java.io.ByteArrayOutputStream();
        writeInt(body, raw, 0);
        writeInt(body, raw, 32);
        byte[] b = body.toByteArray();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(0x30);
        out.write(b.length);
        out.write(b, 0, b.length);
        return out.toByteArray();
    }

    private void writeInt(java.io.ByteArrayOutputStream out, byte[] raw, int offset) {
        int i = offset;
        while (i < offset + 31 && raw[i] == 0) i++;
        byte[] v = java.util.Arrays.copyOfRange(raw, i, offset + 32);
        int len = (v[0] & 0x80) != 0 ? v.length + 1 : v.length;
        out.write(0x02);
        out.write(len);
        if (len > v.length) out.write(0);
        out.write(v, 0, v.length);
    }

    private String padding(String s) {
        int rem = s.length() % 4;
        if (rem == 0) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 4 - rem; i++) sb.append('=');
        return sb.toString();
    }

    private String b64url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
