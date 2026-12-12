"""Obtain a synthetic-user token (issuer mode) and print only metadata (never the token).
To capture the token for a run, redirect inside your own shell session only:
  $env:LAB_ACCESS_TOKEN = python scripts/obtain_test_token.py --raw   (lab machine only)
Subject to VERIFY.md #1: issuer, grant & DPoP binding must match DECISIONS/config.
"""
import argparse
import base64
import json
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from lab_common import TokenProvider  # noqa: E402
from dpop_client import generate_key, thumbprint, public_jwk  # noqa: E402


def unverified_claims(token: str) -> dict:
    seg = token.split(".")[1]
    seg += "=" * (-len(seg) % 4)
    return json.loads(base64.urlsafe_b64decode(seg))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--user", default=os.environ.get("LAB_USERNAME", "victim"))
    ap.add_argument("--dpop", action="store_true", help="bind token request with a fresh DPoP key (key not persisted)")
    ap.add_argument("--raw", action="store_true", help="print the raw token to stdout (lab shell capture only)")
    args = ap.parse_args()
    key = generate_key() if args.dpop else None
    token = TokenProvider(dpop_key=key).get(args.user)
    if args.raw:
        print(token)
        return
    c = unverified_claims(token)
    meta = {k: c.get(k) for k in ("iss", "sub", "aud", "exp", "iat", "jti")}
    meta["cnf"] = c.get("cnf")
    if key is not None:
        meta["client_key_thumbprint_jkt"] = thumbprint(public_jwk(key))
        meta["bound_matches_client_key"] = (c.get("cnf", {}).get("jkt") == meta["client_key_thumbprint_jkt"])
    print(json.dumps(meta, indent=2))
    print("(metadata only — token itself not printed; use --raw only into a lab shell variable)", file=sys.stderr)


if __name__ == "__main__":
    main()
