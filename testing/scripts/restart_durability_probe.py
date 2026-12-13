"""Restart-durability probe: does revocation survive an app restart?

phase1: fetch token (env as valid_controls), verify protected=200, POST /auth/logout,
        verify protected=401, SAVE token to --token-file (default %TEMP%/opencode/...).
        Then restart the app outside this script:  docker compose restart app  (or stop/start jar)
phase2: read saved token, call protected endpoint, print verdict:
        200 = denylist LOST on restart (in-memory finding); 401 = revocation durable.
        Deletes the token file afterwards. Exit 0 whenever the probe completes (either outcome is evidence).
"""
import argparse
import os
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent / "client"))
import requests  # noqa: E402

from lab_common import TokenProvider, protected_action_completed  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("phase", choices=["phase1", "phase2"])
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://127.0.0.1:8080"))
    ap.add_argument("--token-file", default=str(Path(os.environ.get("TEMP", ".")) / "opencode" / "restart-probe-token.txt"))
    args = ap.parse_args()
    url = f"{args.base.rstrip('/')}/api/protected"
    logout_url = f"{args.base.rstrip('/')}/auth/logout"

    if args.phase == "phase1":
        provider = TokenProvider()
        if provider.mode != "issuer":
            sys.exit("needs issuer mode: LAB_TOKEN_URL + LAB_CLIENT_ID/SECRET/USERNAME/PASSWORD")
        token = provider.get()
        h = {"Authorization": f"Bearer {token}"}
        r1 = requests.get(url, headers=h, timeout=10)
        r2 = requests.post(logout_url, headers=h, timeout=10)
        r3 = requests.get(url, headers=h, timeout=10)
        print(f"before logout: {r1.status_code} protected={protected_action_completed(r1)}")
        print(f"logout: {r2.status_code} {r2.text[:200]}")
        print(f"after logout (same process): {r3.status_code} protected={protected_action_completed(r3)}")
        Path(args.token_file).parent.mkdir(parents=True, exist_ok=True)
        Path(args.token_file).write_text(token, encoding="utf-8")
        print(f"token saved to {args.token_file}")
        print("NOW restart the app (e.g. docker compose restart app), wait for health, then run phase2.")
    else:
        token = Path(args.token_file).read_text(encoding="utf-8").strip()
        r = requests.get(url, headers={"Authorization": f"Bearer {token}"}, timeout=10)
        ok = protected_action_completed(r)
        print(f"after restart replay: {r.status_code} protected={ok}")
        print("VERDICT: denylist LOST on restart (token works again)" if ok
              else "VERDICT: revocation DURABLE across restart")
        Path(args.token_file).unlink(missing_ok=True)
        print("token file deleted")


if __name__ == "__main__":
    main()
