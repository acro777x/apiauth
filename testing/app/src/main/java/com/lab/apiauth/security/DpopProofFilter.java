package com.lab.apiauth.security;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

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
 * Manual RFC 9449 DPoP proof validation (enabled only in C2: app.dpop.enabled=true).
 * Registered AFTER the bearer-token filter, so cnf.jkt comes from the already
 * signature-validated Jwt — never from an unverified decode.
 * Checks: typ, alg allowlist (ES256 only in this scaffold), public jwk only,
 * signature, htm, htu (DECISIONS ⑦), iat window, ath, cnf.jkt == thumbprint(jwk), jti replay cache.
 * [VERIFY] If the pinned Spring/Keycloak version validates DPoP natively (VERIFY.md #1/#2),
 * prefer the native validator and delete/adjust this filter — do not stack both blindly.
 */
@Component
@ConditionalOnProperty(prefix = "app.dpop", name = "enabled", havingValue = "true")
public class DpopProofFilter extends OncePerRequestFilter {

    private final JtiReplayCache replayCache;
    private final long windowSeconds;

    public DpopProofFilter(JtiReplayCache replayCache,
                           @Value("${app.dpop.proof-window-seconds:300}") long windowSeconds) {
        this.replayCache = replayCache;
        this.windowSeconds = windowSeconds;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // Protected HTTP, ticket issuance (Design B), logout, and the WS upgrade all require proof in C2.
        return !(path.startsWith("/api/") || path.equals("/ws") || path.startsWith("/ws/")
                || path.equals("/auth/ticket") || path.equals("/auth/logout"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws jakarta.servlet.ServletException, java.io.IOException {
        try {
            validate(req);
            chain.doFilter(req, res);
        } catch (IllegalArgumentException e) {
            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
            res.getWriter().write("{\"error\":\"invalid_dpop_proof\",\"reason\":\"" + e.getMessage() + "\"}");
        } catch (Exception e) {
            // Lab diagnostics: log type+message server-side only (never tokens/proofs).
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
        if (!(authentication instanceof org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken)) {
            throw new IllegalArgumentException("access_token_not_validated_upstream");
        }
        Jwt jwt = ((org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken) authentication).getToken();
        Map<String, Object> cnf = jwt.getClaimAsMap("cnf");
        if (cnf == null || cnf.get("jkt") == null) throw new IllegalArgumentException("token_not_dpop_bound");
        String expectedJkt = String.valueOf(cnf.get("jkt"));

        SignedJWT signed = SignedJWT.parse(proof);
        Object typ = signed.getHeader().toJSONObject().get("typ");
        if (!"dpop+jwt".equals(typ)) throw new IllegalArgumentException("bad_typ");
        Object alg = signed.getHeader().toJSONObject().get("alg");
        if (!"ES256".equals(alg)) throw new IllegalArgumentException("alg_not_allowed");

        @SuppressWarnings("unchecked")
        Map<String, Object> jwk = (Map<String, Object>) signed.getHeader().toJSONObject().get("jwk");
        if (jwk == null || jwk.containsKey("d") || jwk.containsKey("k")) throw new IllegalArgumentException("bad_jwk");
        if (!"EC".equals(jwk.get("kty")) || !"P-256".equals(jwk.get("crv"))) throw new IllegalArgumentException("unsupported_key");

        String jkt = thumbprintEc(jwk.get("crv").toString(), jwk.get("x").toString(), jwk.get("y").toString());
        if (!expectedJkt.equals(jkt)) throw new IllegalArgumentException("jkt_mismatch");

        JWTClaimsSet claims = signed.getJWTClaimsSet();
        if (claims.getStringClaim("htm") == null || !claims.getStringClaim("htm").equalsIgnoreCase(req.getMethod()))
            throw new IllegalArgumentException("htm_mismatch");
        String expectedHtu = normaliseHtu(req);
        String proofHtu = claims.getStringClaim("htu");
        if (proofHtu == null || !normaliseHtu(proofHtu).equals(expectedHtu)) throw new IllegalArgumentException("htu_mismatch");

        Object iatObj = claims.getClaim("iat");
        long iatEpoch = iatObj instanceof Number n ? n.longValue()
                : iatObj instanceof Date d ? d.toInstant().getEpochSecond() : -1L;
        if (iatEpoch < 0 || Math.abs(Instant.now().getEpochSecond() - iatEpoch) > windowSeconds)
            throw new IllegalArgumentException("iat_out_of_window");

        String expectedAth = b64url(MessageDigest.getInstance("SHA-256").digest(accessToken.getBytes(StandardCharsets.UTF_8)));
        if (!expectedAth.equals(claims.getStringClaim("ath"))) throw new IllegalArgumentException("ath_mismatch");

        if (!verifyEs256(signed, jwk)) throw new IllegalArgumentException("bad_signature");

        String jti = claims.getStringClaim("jti");
        if (jti == null || jti.isBlank()) throw new IllegalArgumentException("missing_jti");
        if (!replayCache.recordIfAbsent(jkt, jti)) throw new IllegalArgumentException("proof_replay");
    }

    /** DECISIONS ⑦: http(s) scheme of the request, host, path only (no query/fragment). ws->http, wss->https. */
    private String normaliseHtu(HttpServletRequest req) {
        String scheme = req.getScheme();
        String htu = scheme + "://" + req.getHeader("Host") + req.getRequestURI();
        return normaliseHtu(htu);
    }

    private String normaliseHtu(String htu) {
        String s = htu.split("[?#]")[0];
        if (s.startsWith("ws://")) s = "http://" + s.substring("ws://".length());
        else if (s.startsWith("wss://")) s = "https://" + s.substring("wss://".length());
        return s;
    }

    /** RFC 7638 thumbprint for EC keys: lexicographic JSON {"crv","kty","x","y"}. */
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
        byte[] der = toDer(rawSig);
        Signature verifier = Signature.getInstance("SHA256withECDSA");
        verifier.initVerify(pub);
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        return verifier.verify(der);
    }

    private byte[] toDer(byte[] raw) { // 64-byte JWS R||S -> DER SEQUENCE of two INTEGERs (length computed, not assumed)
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
        return rem == 0 ? "" : "=".repeat(4 - rem);
    }

    private String b64url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
