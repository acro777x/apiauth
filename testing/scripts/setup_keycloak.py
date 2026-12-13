"""Create the lab realm/client/users in Keycloak via Admin API (idempotent).

Prereqs: Keycloak from docker-compose.yml is up (admin bootstrap user set there).
Env (lab defaults shown): KC_BASE=http://127.0.0.1:8081 KC_ADMIN_USER=admin
KC_ADMIN_PASSWORD=admin-dev-only LAB_CLIENT_SECRET=lab-secret LAB_PASSWORD=labpass123
Creates: realm "lab", confidential client "api-auth" (direct access grants ON,
access-token audience mapper for aud=api-auth), users victim+recipient (password).
Then fetches one password-grant token and prints iss/aud/sub only (never the token).
Run: python scripts/setup_keycloak.py   (from api auth/, client venv active)
"""
import base64
import json
import os
import sys

import requests

BASE = os.environ.get("KC_BASE", "http://127.0.0.1:8081").rstrip("/")
ADMIN = os.environ.get("KC_ADMIN_USER", "admin")
ADMIN_PW = os.environ.get("KC_ADMIN_PASSWORD", "admin-dev-only")
CLIENT_SECRET = os.environ.get("LAB_CLIENT_SECRET", "lab-secret")
USER_PW = os.environ.get("LAB_PASSWORD", "labpass123")
REALM = "lab"


def admin_token() -> str:
    r = requests.post(f"{BASE}/realms/master/protocol/openid-connect/token", data={
        "grant_type": "password", "client_id": "admin-cli",
        "username": ADMIN, "password": ADMIN_PW}, timeout=15)
    r.raise_for_status()
    return r.json()["access_token"]


def main():
    tok = admin_token()
    h = {"Authorization": f"Bearer {tok}", "Content-Type": "application/json"}
    api = f"{BASE}/admin/realms"

    r = requests.post(api, headers=h, json={"realm": REALM, "enabled": True}, timeout=15)
    print(f"realm {REALM}: {r.status_code} (201 created, 409 exists)")

    r = requests.post(f"{api}/{REALM}/clients", headers=h, json={
        "clientId": "api-auth", "name": "api-auth lab", "protocol": "openid-connect",
        "publicClient": False, "secret": CLIENT_SECRET,
        "standardFlowEnabled": True, "directAccessGrantsEnabled": True,
        "serviceAccountsEnabled": False, "authorizationServicesEnabled": False,
        "redirectUris": ["http://127.0.0.1:8081/*", "http://localhost:8081/*"],
        "webOrigins": ["+"], "attributes": {"post.logout.redirect.uris": "http://127.0.0.1:8081/*"},
    }, timeout=15)
    print(f"client api-auth: {r.status_code}")
    r = requests.get(f"{api}/{REALM}/clients", headers=h, params={"clientId": "api-auth"}, timeout=15)
    client_uuid = r.json()[0]["id"]

    r = requests.post(f"{api}/{REALM}/clients/{client_uuid}/protocol-mappers/models", headers=h, json={
        "name": "lab-audience", "protocol": "openid-connect",
        "protocolMapper": "oidc-audience-mapper", "consentRequired": False,
        "config": {"included-client-audience": "api-auth", "id-token-claim": "false",
                   "access-token-claim": "true", "introspection-token-claim": "true"},
    }, timeout=15)
    print(f"audience mapper: {r.status_code} (201 created, 409 exists)")

    # KC26: oidc-audience-mapper alone did not add aud in lab tests (aud stayed "account").
    # Working recipe (verified live): client scope "lab-aud" as DEFAULT scope on the client,
    # with a hard-coded aud claim mapper -> token aud becomes ["api-auth","account"].
    r = requests.get(f"{api}/{REALM}/client-scopes", headers=h, timeout=15)
    scope = next((s for s in r.json() if s["name"] == "lab-aud"), None)
    if scope is None:
        requests.post(f"{api}/{REALM}/client-scopes", headers=h,
                      json={"name": "lab-aud", "protocol": "openid-connect"}, timeout=15)
        scope = next(s for s in requests.get(f"{api}/{REALM}/client-scopes", headers=h, timeout=15).json()
                     if s["name"] == "lab-aud")
    sid = scope["id"]
    r = requests.post(f"{api}/{REALM}/client-scopes/{sid}/protocol-mappers/models", headers=h, json={
        "name": "lab-aud-claim", "protocol": "openid-connect",
        "protocolMapper": "oidc-hardcoded-claim-mapper", "consentRequired": False,
        "config": {"claim.name": "aud", "claim.value": "api-auth", "claim.value.type": "String",
                   "jsonType.label": "String", "id.token.claim": "false",
                   "access-token-claim": "true", "introspection.token.claim": "true",
                   "access.token.claim": "true", "introspection.token.claim": "true"}}, timeout=15)
    print(f"lab-aud hard-coded mapper: {r.status_code} (201 created, 409 exists)")
    r = requests.put(f"{api}/{REALM}/clients/{client_uuid}/default-client-scopes/{sid}", headers=h, timeout=15)
    print(f"assign lab-aud as default scope: {r.status_code}")

    for name in ("victim", "recipient"):
        r = requests.post(f"{api}/{REALM}/users", headers=h, json={
            "username": name, "email": f"{name}@lab.local", "emailVerified": True, "enabled": True,
            "credentials": [{"type": "password", "value": USER_PW, "temporary": False}],
        }, timeout=15)
        print(f"user {name}: {r.status_code} (201 created, 409 exists)")
        # KC26: API-created users can carry pending required actions -> password grant
        # fails with "Account is not fully set up". Clear them + reset password explicitly.
        r = requests.get(f"{api}/{REALM}/users", headers=h, params={"username": name, "exact": "true"}, timeout=15)
        uid = r.json()[0]["id"]
        requests.put(f"{api}/{REALM}/users/{uid}", headers=h, json={
            "firstName": name.capitalize(), "lastName": "LabUser",
            "emailVerified": True, "enabled": True, "requiredActions": []}, timeout=15)
        r = requests.put(f"{api}/{REALM}/users/{uid}/reset-password", headers=h, json={
            "type": "password", "value": USER_PW, "temporary": False}, timeout=15)
        print(f"user {name} setup-fix: reset-password {r.status_code}")

    # Smoke: password-grant token (print metadata only)
    r = requests.post(f"{BASE}/realms/{REALM}/protocol/openid-connect/token", data={
        "grant_type": "password", "client_id": "api-auth", "client_secret": CLIENT_SECRET,
        "username": "victim", "password": USER_PW, "scope": "openid"}, timeout=15)
    r.raise_for_status()
    seg = r.json()["access_token"].split(".")[1]
    seg += "=" * (-len(seg) % 4)
    claims = json.loads(base64.urlsafe_b64decode(seg))
    print("token iss:", claims.get("iss"), "| aud:", claims.get("aud"), "| sub:", claims.get("sub"))
    print("KEYCLOAK LAB SETUP OK -> host token url:", f"{BASE}/realms/{REALM}/protocol/openid-connect/token")


if __name__ == "__main__":
    main()
