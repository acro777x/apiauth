package com.example.java_chatroom.lab;

import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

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
 * RFC 9449 DPoP proof validation, identical checks to Systems A/B:
 * typ, ES256 allowlist, public jwk only, signature, htm, htu (http scheme,
 * DECISIONS ⑦), iat window, ath, cnf.jkt == thumbprint(jwk), jti replay cache.
 * Caller must have already validated the access token signature (JwtDecoder).
 */
@Component
public class LabDpopValidator {

    private final JtiReplayCache replayCache;
    private final long windowSeconds;

    public LabDpopValidator(JtiReplayCache replayCache,
                            @org.springframework.beans.factory.annotation.Value("${app.dpop.proof-window-seconds:300}") long windowSeconds) {
        this.replayCache = replayCache;
        this.windowSeconds = windowSeconds;
    }

    public void validate(Jwt jwt, String accessToken, String proof, String htm, String expectedHtu) {
        try {
            doValidate(jwt, accessToken, proof, htm, expectedHtu);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("dpop_verification_error:" + e.getClass().getSimpleName());
        }
    }

    private void doValidate(Jwt jwt, String accessToken, String proof, String htm, String expectedHtu) throws Exception {
        if (proof == null || proof.isBlank()) throw new IllegalArgumentException("missing_proof");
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
        if (claims.getStringClaim("htm") == null || !claims.getStringClaim("htm").equalsIgnoreCase(htm))
            throw new IllegalArgumentException("htm_mismatch");
        String proofHtu = claims.getStringClaim("htu");
        if (proofHtu == null || !normaliseHtu(proofHtu).equals(normaliseHtu(expectedHtu)))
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

    public static String normaliseHtu(String htu) {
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
