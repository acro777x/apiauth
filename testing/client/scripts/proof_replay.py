"""E6 / TC-05,TC-13 — DPoP proof replay, cache on/off (server config is operator-set).
Each trial: one genuine proof used for the original request, then the IDENTICAL
proof+token replayed immediately (inside iat window). Success = protected data.
CACHE-OFF IS LAB-ONLY: never run against a reachable non-lab server.
Usage: python scripts/proof_replay.py --trials 50 --jti-cache-enabled true|false --out ../../data/raw/e6.csv
"""
import argparse
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402

from dpop_client import generate_key  # noqa: E402
from lab_common import TokenProvider, base_row, new_run_id, now_utc, protected_action_completed, write_rows  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--trials", type=int, default=50)
    ap.add_argument("--jti-cache-enabled", choices=["true", "false"], required=True)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    if args.jti_cache_enabled == "false":
        host = args.base.replace("http://", "").replace("https://", "")
        if not any(h in host for h in ("localhost", "127.0.0.1", "0.0.0.0")):
            raise SystemExit("REFUSED: cache-off proof replay only against a lab (localhost) server.")
    url = f"{args.base.rstrip('/')}/api/protected"
    key = generate_key()
    provider = TokenProvider(dpop_key=key)
    run_id = new_run_id()
    rows = []

    from dpop_client import dpop_headers
    for i in range(1, args.trials + 1):
        token = provider.get()
        headers = dpop_headers(key, token, "GET", url)  # captured proof+token pair
        r1 = requests.get(url, headers=headers, timeout=10)
        if not protected_action_completed(r1):
            raise RuntimeError(f"trial {i}: original request failed (status={r1.status_code}) — proof/server not working, abort")
        start = time.monotonic()
        r2 = requests.get(url, headers=headers, timeout=10)  # identical replay
        ok = protected_action_completed(r2)
        row = base_row("E6", run_id, "C2", "TC-13" if args.jti_cache_enabled == "true" else "TC-05")
        row.update({
            "trial_id": i, "timestamp_utc": now_utc(), "client_role": "attacker-replay",
            "endpoint_or_ws_path": "/api/protected", "request_method": "GET", "token_type": "dpop",
            "token_validity_state": "valid-unrevoked", "dpop_enabled": "true",
            "dpop_proof_present": "true", "dpop_proof_valid": "true",
            "jti_cache_enabled": args.jti_cache_enabled,
            "request_sent_timestamp_utc": now_utc(), "http_status": r2.status_code,
            "authorization_decision": "allow" if ok else "deny",
            "protected_action_completed": str(ok).lower(),
            "latency_ms": round((time.monotonic() - start) * 1000, 1),
            "notes": "identical proof+token replayed once, inside iat window",
        })
        rows.append(row)
    write_rows(args.out, rows)
    print(f"replay successes: {sum(r['protected_action_completed']=='true' for r in rows)}/{len(rows)}")


if __name__ == "__main__":
    main()
