"""
DPoP client proof generation (RFC 9449) — test-client side only.

Server must check ALL of: typ=dpop+jwt, alg allowlist, public jwk only,
signature by that jwk, htm, htu (DECISIONS ⑦: http(s) scheme), iat window,
ath == SHA-256(access token), cnf.jkt == thumbprint(proof jwk), jti replay cache.
This module only *generates* proofs; validity is whatever the server decides.
Never log/store private keys or access tokens.
"""
from __future__ import annotations

import base64
import hashlib
import json
import time
import uuid

from jwcrypto import jwk, jwt


def _b64url(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode("ascii")


def generate_key() -> jwk.JWK:
    """Fresh EC P-256 keypair (ES256). Private part stays in-process / victim client only."""
    return jwk.JWK.generate(kty="EC", crv="P-256")


def public_jwk(key: jwk.JWK) -> dict:
    """Public JWK only — strips any private members."""
    pub = key.export_public(as_dict=True)
    return {k: pub[k] for k in ("kty", "crv", "x", "y") if k in pub}


def thumbprint(pub: dict) -> str:
    """RFC 7638 JWK thumbprint for EC keys (canonical lexicographic JSON)."""
    canonical = json.dumps(
        {"crv": pub["crv"], "kty": pub["kty"], "x": pub["x"], "y": pub["y"]},
        sort_keys=True, separators=(",", ":"),
    ).encode("utf-8")
    return _b64url(hashlib.sha256(canonical).digest())


def access_token_hash(access_token: str) -> str:
    """ath claim: base64url(SHA-256(access token)), no padding (RFC 9449 §4.2)."""
    return _b64url(hashlib.sha256(access_token.encode("utf-8")).digest())


def normalise_htu(url: str) -> str:
    """
    DECISIONS ⑦: htu is the HTTP target URI. ws:// -> http://, wss:// -> https://,
    query/fragment stripped. Client and server MUST agree on this.
    """
    u = url.split("?")[0].split("#")[0]
    if u.startswith("ws://"):
        u = "http://" + u[len("ws://"):]
    elif u.startswith("wss://"):
        u = "https://" + u[len("wss://"):]
    return u


def dpop_proof(key: jwk.JWK, htm: str, htu: str, access_token: str | None = None,
               *, iat: int | None = None, jti: str | None = None) -> str:
    """
    Build a signed DPoP proof JWT.
    htu is normalised via DECISIONS ⑦ before signing.
    ath is included iff access_token is given (protected-resource requests).
    """
    header = {"typ": "dpop+jwt", "alg": "ES256", "jwk": public_jwk(key)}
    claims = {
        "jti": jti or str(uuid.uuid4()),
        "htm": htm.upper(),
        "htu": normalise_htu(htu),
        "iat": int(time.time()) if iat is None else int(iat),
    }
    if access_token:
        claims["ath"] = access_token_hash(access_token)
    token = jwt.JWT(header=header, claims=claims)
    token.make_signed_token(key)
    return token.serialize()


def bearer_headers(access_token: str) -> dict:
    return {"Authorization": f"Bearer {access_token}"}


def dpop_headers(key: jwk.JWK, access_token: str, htm: str, htu: str) -> dict:
    return {
        "Authorization": f"DPoP {access_token}",
        "DPoP": dpop_proof(key, htm, htu, access_token),
    }
