"""TC-07 — expired token rejected (Bucket-A control, was SKIP everywhere).
Creates/uses a short-TTL Keycloak client (access.token.lifespan=60s, aud=api-auth
via the lab-aud default scope), fetches a token, proves it works, waits past exp,
then expects 401. Run twice: --config bearer (app DPOP_ENABLED=false) and
--config dpop (app DPOP_ENABLED=true; token request carries a DPoP proof so the
token is cnf-bound when the issuer supports it — cnf presence is printed).
Env: KC_BASE, KC_ADMIN_USER/PASSWORD, LAB_CLIENT_SECRET, LAB_PASSWORD (as setup_keycloak.py).
Writes one CSV row per config attempt to --out (lab_common schema, gitignored smoke-*).
"""
import argparse
import base64
import json
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "client"))
import requests  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key, dpop_proof  # noqa: E402
from lab_common import base_row, new_run_id, protected_action_completed, write_rows  # noqa: E402

BASE = os.environ.get("KC_BASE", "http://127.0.0.1:8081").rstrip("/")
ADMIN = os.environ.get("KC_ADMIN_USER", "admin")
ADMIN_PW = os.environ.get("KC_ADMIN_PASSWORD", "admin-dev-only")
SECRET = os.environ.get("LAB_CLIENT_SECRET", "lab-secret")
USER_PW = os.environ.get("LAB_PASSWORD", "labpass123")
SHORT_CLIENT = "api-auth-shortttl"
TTL = 60


def claims(token):
    seg = token.split(".")[1]
    seg += "=" * (-len(seg) % 4)
    return json.loads(base64.urlsafe_b64decode(seg))


def ensure_short_client(h):
    api = f"{BASE}/admin/realms/lab"
    r = requests.get(f"{api}/clients", headers=h, params={"clientId": SHORT_CLIENT}, timeout=15)
    if r.json():
        cid = r.json()[0]["id"]
        requests.put(f"{api}/clients/{cid}", headers=h, json={
            "attributes": {"access.token.lifespan": str(TTL)}}, timeout=15)
        return cid
    r = requests.post(f"{api}/clients", headers=h, json={
        "clientId": SHORT_CLIENT, "protocol": "openid-connect", "publicClient": False,
        "secret": SECRET, "standardFlowEnabled": True, "directAccessGrantsEnabled": True,
        "attributes": {"access.token.lifespan": str(TTL)},
        "redirectUris": ["http://127.0.0.1:8081/*"]}, timeout=15)
    r.raise_for_status()
    cid = requests.get(f"{api}/clients", headers=h, params={"clientId": SHORT_CLIENT}, timeout=15).json()[0]["id"]
    scopes = requests.get(f"{api}/client-scopes", headers=h, timeout=15).json()
    lab_aud = next((s for s in scopes if s["name"] == "lab-aud"), None)
    if lab_aud:
        requests.put(f"{api}/clients/{cid}/default-client-scopes/{lab_aud['id']}", headers=h, timeout=15)
    return cid


def get_token(config, key):
    data = {"grant_type": "password", "client_id": SHORT_CLIENT, "client_secret": SECRET,
            "username": "victim", "password": USER_PW}
    headers = {}
    if config == "dpop":
        headers["DPoP"] = dpop_proof(key, "POST", f"{BASE}/realms/lab/protocol/openid-connect/token")
    r = requests.post(f"{BASE}/realms/lab/protocol/openid-connect/token", data=data, headers=headers, timeout=15)
    if r.status_code != 200:
        print(f"token request ({config}) failed {r.status_code}: {r.text[:200]}")
        r.raise_for_status()
    return r.json()["access_token"]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://127.0.0.1:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    tok = requests.post(f"{BASE}/realms/master/protocol/openid-connect/token", data={
        "grant_type": "password", "client_id": "admin-cli", "username": ADMIN,
        "password": ADMIN_PW}, timeout=15).json()["access_token"]
    ensure_short_client({"Authorization": f"Bearer {tok}", "Content-Type": "application/json"})

    key = generate_key() if args.config == "dpop" else None
    token = get_token(args.config, key)
    c = claims(token)
    print(f"[{args.config}] token iss={c.get('iss')} aud={c.get('aud')} cnf={c.get('cnf')} exp-iat={c.get('exp', 0) - c.get('iat', 0)}s")
    url = f"{args.base.rstrip('/')}/api/protected"

    def call():
        hdrs = bearer_headers(token) if args.config == "bearer" else dpop_headers(key, token, "GET", url)
        return requests.get(url, headers=hdrs, timeout=10)

    before = call()
    ok_before = protected_action_completed(before)
    print(f"[{args.config}] before expiry: status={before.status_code} protected={ok_before}")
    # Spring's default JwtValidator allows 60s clock skew past exp (observed: still 200 at exp+2s).
    wait = max(0, c["exp"] - int(time.time()) + 65)
    print(f"[{args.config}] waiting {wait}s for expiry...")
    time.sleep(wait)
    after = call()
    ok_after = protected_action_completed(after)
    passed = ok_before and after.status_code == 401 and not ok_after
    print(f"[{args.config}] after expiry: status={after.status_code} protected={ok_after} -> TC-07 {'PASS' if passed else 'FAIL'}")

    row = base_row("TC07", new_run_id(), "C1" if args.config == "bearer" else "C2", "TC-07")
    row.update({
        "client_role": "victim", "synthetic_user_id": "victim", "endpoint_or_ws_path": "/api/protected",
        "request_method": "GET", "token_type": args.config,
        "token_validity_state": f"expired (ttl={c.get('exp',0)-c.get('iat',0)}s, waited past exp)",
        "dpop_enabled": str(args.config == "dpop").lower(),
        "dpop_proof_present": "true" if args.config == "dpop" else "false",
        "dpop_proof_valid": "true" if (args.config == "dpop" and ok_before) else "false",
        "http_status": after.status_code,
        "authorization_decision": "deny" if after.status_code == 401 else "allow",
        "protected_action_completed": str(ok_after).lower(),
        "notes": f"issuer=Keycloak shortttl client; cnf={c.get('cnf')}; before_expiry_status={before.status_code}; waited_past_exp_plus_60s_skew=True",
    })
    write_rows(args.out, [row])
    sys.exit(0 if passed else 1)


if __name__ == "__main__":
    main()
