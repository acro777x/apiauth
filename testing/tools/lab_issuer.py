"""
Minimal lab issuer for LOCAL SMOKE TESTS ONLY — not the study issuer.
Issues RS256 JWTs for synthetic users (password grant, any password),
binds cnf.jkt from the DPoP proof header if present (without verifying the
proof signature — a documented simplification). The real study must use
Keycloak (VERIFY.md #1) or a properly implemented lab issuer.
Binds 127.0.0.1 only. Never expose.
Usage: python tools/lab_issuer.py --port 18081   (run from client venv: cryptography needed)
"""
import argparse
import base64
import hashlib
import json
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

from cryptography.hazmat.primitives import hashes
from cryptography.hazmat.primitives.asymmetric import padding, rsa

KEY = rsa.generate_private_key(public_exponent=65537, key_size=2048)
KID = "lab-smoke-1"
USERS = {"victim", "recipient"}
TTL = 1800  # 30 min — DECISIONS ④


def b64u(b: bytes) -> str:
    return base64.urlsafe_b64encode(b).rstrip(b"=").decode()


def jwk_thumbprint(jwk: dict) -> str:
    canonical = json.dumps({"crv": jwk["crv"], "kty": jwk["kty"], "x": jwk["x"], "y": jwk["y"]},
                           sort_keys=True, separators=(",", ":")).encode()
    return b64u(hashlib.sha256(canonical).digest())


def sign_rs256(header: dict, claims: dict) -> str:
    msg = f"{b64u(json.dumps(header, separators=(',', ':')).encode())}.{b64u(json.dumps(claims, separators=(',', ':')).encode())}"
    sig = KEY.sign(msg.encode(), padding.PKCS1v15(), hashes.SHA256())
    return f"{msg}.{b64u(sig)}"


def pub_jwks() -> dict:
    n = KEY.public_key().public_numbers()
    def enc(x):
        return b64u(x.to_bytes((x.bit_length() + 7) // 8, "big"))
    return {"keys": [{"kty": "RSA", "kid": KID, "use": "sig", "alg": "RS256",
                      "n": enc(n.n), "e": enc(n.e)}]}


class H(BaseHTTPRequestHandler):
    issuer = ""  # set in main

    def log_message(self, *a):  # quiet; never log tokens/bodies
        pass

    def _json(self, obj, code=200):
        body = json.dumps(obj).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = urlparse(self.path).path
        if path.endswith("/protocol/openid-connect/certs"):
            self._json(pub_jwks())
        elif path.endswith("/.well-known/openid-configuration"):
            self._json({
                "issuer": self.issuer,
                "jwks_uri": f"{self.issuer}/protocol/openid-connect/certs",
                "token_endpoint": f"{self.issuer}/protocol/openid-connect/token",
            })
        else:
            self._json({"error": "not_found"}, 404)

    def do_POST(self):
        path = urlparse(self.path).path
        if not path.endswith("/protocol/openid-connect/token"):
            self._json({"error": "not_found"}, 404); return
        length = int(self.headers.get("Content-Length") or 0)
        form = parse_qs(self.rfile.read(length).decode())
        user = (form.get("username") or [""])[0]
        if user not in USERS:
            self._json({"error": "invalid_grant", "error_description": "unknown synthetic user"}, 400); return
        now = int(time.time())
        claims = {"iss": self.issuer, "sub": user, "aud": "api-auth",
                  "iat": now, "exp": now + TTL, "jti": str(uuid.uuid4()), "scope": "openid"}
        proof = self.headers.get("DPoP")  # bind cnf.jkt (signature NOT verified — smoke simplification)
        if proof:
            try:
                head = json.loads(base64.urlsafe_b64decode(proof.split(".")[0] + "=="))
                claims["cnf"] = {"jkt": jwk_thumbprint(head["jwk"])}
            except Exception:
                self._json({"error": "invalid_dpop_proof"}, 400); return
        token = sign_rs256({"alg": "RS256", "typ": "JWT", "kid": KID}, claims)
        self._json({"access_token": token, "token_type": "Bearer", "expires_in": TTL})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--host", default="127.0.0.1")
    ap.add_argument("--port", type=int, default=18081)
    args = ap.parse_args()
    H.issuer = f"http://{args.host}:{args.port}/realms/lab"
    print(f"lab issuer (SMOKE ONLY) at {H.issuer}")
    ThreadingHTTPServer((args.host, args.port), H).serve_forever()


if __name__ == "__main__":
    main()
