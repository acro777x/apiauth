"""Unit tests for DPoP proof generation. These test the CLIENT library only —
they say nothing about any server. Server validation is tested live via TC-01..16.
Header/claims are decoded manually (base64url segments) so the test does not
depend on jwcrypto's unverified-decode API."""
import base64
import hashlib
import json
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))

from cryptography.exceptions import InvalidSignature  # noqa: E402
from cryptography.hazmat.primitives.asymmetric import ec  # noqa: E402
from cryptography.hazmat.primitives.asymmetric.utils import encode_dss_signature  # noqa: E402
from cryptography.hazmat.primitives.hashes import SHA256  # noqa: E402

from dpop_client import (  # noqa: E402
    access_token_hash, dpop_proof, generate_key, normalise_htu,
    public_jwk, thumbprint,
)


def _segment(compact: str, idx: int) -> dict:
    seg = compact.split(".")[idx]
    seg += "=" * (-len(seg) % 4)
    return json.loads(base64.urlsafe_b64decode(seg))


def _header(compact: str) -> dict:
    return _segment(compact, 0)


def _claims(compact: str) -> dict:
    return _segment(compact, 1)


def test_public_jwk_has_no_private_material():
    pub = public_jwk(generate_key())
    assert set(pub) == {"kty", "crv", "x", "y"}
    assert "d" not in pub and "k" not in pub


def test_thumbprint_matches_rfc7638():
    pub = public_jwk(generate_key())
    canonical = json.dumps(
        {"crv": pub["crv"], "kty": pub["kty"], "x": pub["x"], "y": pub["y"]},
        sort_keys=True, separators=(",", ":")).encode()
    expected = base64.urlsafe_b64encode(hashlib.sha256(canonical).digest()).rstrip(b"=").decode()
    assert thumbprint(pub) == expected


def test_proof_header_and_claims():
    key = generate_key()
    token = "synthetic-token-for-test"
    proof = dpop_proof(key, "GET", "ws://localhost:8080/ws?ticket=abc", token)
    header, claims = _header(proof), _claims(proof)
    assert header["typ"] == "dpop+jwt"
    assert header["alg"] == "ES256"
    assert set(header["jwk"]) == {"kty", "crv", "x", "y"}
    assert claims["htm"] == "GET"
    # DECISIONS ⑦: ws:// normalised to http://, query stripped
    assert claims["htu"] == "http://localhost:8080/ws"
    assert abs(claims["iat"] - int(time.time())) <= 5
    assert claims["jti"]
    assert claims["ath"] == access_token_hash(token)


def test_proof_signature_verifies_with_public_key_only():
    # Independent ES256 verification with `cryptography` (not jwcrypto's verifier,
    # which requires a kid our RFC 9449 proof correctly does not carry).
    key = generate_key()
    proof = dpop_proof(key, "GET", "http://localhost:8080/api/protected", "tok")
    pub = public_jwk(key)

    def _b64d(s: str) -> bytes:
        return base64.urlsafe_b64decode(s + "=" * (-len(s) % 4))

    pubkey = ec.EllipticCurvePublicNumbers(
        int.from_bytes(_b64d(pub["x"]), "big"),
        int.from_bytes(_b64d(pub["y"]), "big"),
        ec.SECP256R1(),
    ).public_key()
    head, payload, sig_b64 = proof.split(".")
    raw = _b64d(sig_b64)
    der = encode_dss_signature(int.from_bytes(raw[:32], "big"),
                               int.from_bytes(raw[32:], "big"))
    try:
        pubkey.verify(der, f"{head}.{payload}".encode(), ec.ECDSA(SHA256()))
    except InvalidSignature:
        raise AssertionError("proof signature did not verify with public key only")


def test_proofs_have_unique_jti():
    key = generate_key()
    proofs = [dpop_proof(key, "GET", "http://x/y") for _ in range(20)]
    jtis = {_claims(p)["jti"] for p in proofs}
    assert len(jtis) == 20


def test_normalise_htu():
    assert normalise_htu("ws://h:8080/ws?t=1") == "http://h:8080/ws"
    assert normalise_htu("wss://h/ws") == "https://h/ws"
    assert normalise_htu("http://h/api/protected#frag") == "http://h/api/protected"
