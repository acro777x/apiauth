"""Phase 2 controls — MUST pass before any attack result means anything.
TC-01 valid HTTP | TC-02 valid WS (delivered to 2nd synthetic user) |
TC-06 forged token rejected | TC-07 expired token rejected (SKIP unless LAB_EXPIRED_TOKEN set).
Usage: python scripts/valid_controls.py --base http://localhost:8080 [--config bearer|dpop]
"""
import argparse
import json
import os
import sys
import time
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402
import websocket  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import TokenProvider, protected_action_completed  # noqa: E402


def headers_for(cfg, token, key, method, url):
    return bearer_headers(token) if cfg == "bearer" else dpop_headers(key, token, method, url)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], default="bearer")
    ap.add_argument("--recipient", default=os.environ.get("LAB_USER_RECIPIENT", "recipient"))
    args = ap.parse_args()

    key = generate_key() if args.config == "dpop" else None
    provider = TokenProvider(dpop_key=key)
    token = provider.get()
    results = {}

    # TC-01 valid HTTP
    url = f"{args.base}/api/protected"
    r = requests.get(url, headers=headers_for(args.config, token, key, "GET", url), timeout=10)
    results["TC-01"] = protected_action_completed(r)
    print(f"TC-01 valid HTTP: {'PASS' if results['TC-01'] else 'FAIL'} (status={r.status_code})")

    # TC-02 valid WS: victim sends, recipient must receive
    ws_url = args.base.replace("http://", "ws://").replace("https://", "wss://") + "/ws"
    ws_headers = [f"{k}: {v}" for k, v in headers_for(args.config, token, key, "GET", ws_url).items()]
    mid = f"tc02-{uuid.uuid4().hex[:8]}"
    try:
        import threading
        received = []
        # Recipient authenticates as the SECOND synthetic user (own token/own DPoP key).
        # In env-token mode provider.get() returns the same single token for both sockets —
        # the server then correctly refuses self-delivery and TC-02 FAILs until issuer mode
        # with distinct synthetic users is configured. That failure is honest, not a bug.
        recip_key = generate_key() if args.config == "dpop" else None
        recip_token = provider.get(args.recipient, dpop_key=recip_key)
        recip_headers = [f"{k}: {v}" for k, v in
                         headers_for(args.config, recip_token, recip_key, "GET", ws_url).items()]
        recip = websocket.create_connection(ws_url, header=recip_headers, timeout=5)
        def drain():
            try:
                while True:
                    received.append(recip.recv())
            except Exception:
                return
        t = threading.Thread(target=drain, daemon=True)
        t.start()
        time.sleep(0.3)
        sender = websocket.create_connection(ws_url, header=ws_headers, timeout=5)
        sender.send(json.dumps({"message_id": mid, "to": args.recipient, "body": "synthetic-tc02"}))
        time.sleep(1.0)
        # In this scaffold the server delivers to sockets bound to user `to`.
        # If both sockets share one identity (env-token mode), delivery to self is excluded
        # by the server — TC-02 then correctly FAILs until distinct recipient credentials exist.
        results["TC-02"] = any(mid in m for m in received)
        sender.close(); recip.close()
    except Exception as e:  # handshake failure is a control failure, recorded honestly
        results["TC-02"] = False
        print(f"TC-02 handshake error: {type(e).__name__}")
    print(f"TC-02 valid WS delivery: {'PASS' if results['TC-02'] else 'FAIL'}")

    # TC-06 forged token: tamper payload segment, keep signature segment
    parts = token.split(".")
    if len(parts) == 3:
        forged = ".".join([parts[0], parts[1][::-1], parts[2]])
        r = requests.get(url, headers=headers_for(args.config, forged, key, "GET", url), timeout=10)
        results["TC-06"] = (r.status_code == 401 and not protected_action_completed(r))
    else:
        results["TC-06"] = False
    print(f"TC-06 forged rejected: {'PASS' if results['TC-06'] else 'FAIL'}")

    # TC-07 expired token: cannot be minted by the client; needs a real expired token.
    expired = os.environ.get("LAB_EXPIRED_TOKEN", "")
    if expired:
        r = requests.get(url, headers=headers_for(args.config, expired, key, "GET", url), timeout=10)
        results["TC-07"] = (r.status_code == 401 and not protected_action_completed(r))
        print(f"TC-07 expired rejected: {'PASS' if results['TC-07'] else 'FAIL'} (status={r.status_code})")
    else:
        print("TC-07 expired: SKIP — set LAB_EXPIRED_TOKEN (obtain short-TTL token, let it expire)")

    failed = [k for k, v in results.items() if not v]
    print(f"RESULT: {'ALL PASS' if not failed else 'FAILED: ' + ','.join(failed)}")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()
