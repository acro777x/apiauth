"""E1 / TC-03 — stolen-token replay over HTTP.
Attacker copies victim's genuine token; C1: Bearer only. C2: token only (no proof)
and token + attacker's own (wrong) key proof. Success = protected data returned.
Usage: python scripts/replay_http.py --config bearer|dpop --trials 100 --out ../../data/raw/e1.csv
"""
import argparse
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import (TokenProvider, base_row, new_run_id, now_utc,  # noqa: E402
                        protected_action_completed, write_rows)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--trials", type=int, default=100)
    ap.add_argument("--out", required=True)
    ap.add_argument("--variant", choices=["no-proof", "wrong-key"], default="no-proof",
                    help="C2 attacker variant (ignored for bearer)")
    args = ap.parse_args()

    base = args.base.rstrip("/")
    url = f"{base}/api/protected"
    victim_key = generate_key() if args.config == "dpop" else None
    attacker_key = generate_key()  # never the victim's key
    provider = TokenProvider(dpop_key=victim_key)
    configuration = "C1" if args.config == "bearer" else "C2"
    run_id = new_run_id()
    rows = []

    for i in range(1, args.trials + 1):
        stolen = provider.get()  # genuine victim token, copied to attacker
        if args.config == "bearer":
            headers, proof_present, proof_valid = bearer_headers(stolen), "false", "false"
        elif args.variant == "no-proof":
            headers, proof_present, proof_valid = {"Authorization": f"DPoP {stolen}"}, "false", "false"
        else:
            headers = dpop_headers(attacker_key, stolen, "GET", url)
            proof_present, proof_valid = "true", "false"  # well-formed, wrong key binding
        start = time.monotonic()
        sent_at = now_utc()
        r = requests.get(url, headers=headers, timeout=10)
        latency_ms = round((time.monotonic() - start) * 1000, 1)
        ok = protected_action_completed(r)

        row = base_row("E1", run_id, configuration, "TC-03")
        row.update({
            "trial_id": i, "timestamp_utc": now_utc(), "client_role": "attacker",
            "synthetic_user_id": "victim-stolen-token", "endpoint_or_ws_path": "/api/protected",
            "request_method": "GET", "token_type": args.config,
            "token_validity_state": "valid-unrevoked",
            "dpop_enabled": str(args.config == "dpop").lower(),
            "dpop_proof_present": proof_present, "dpop_proof_valid": proof_valid,
            "request_sent_timestamp_utc": sent_at, "http_status": r.status_code,
            "authorization_decision": "allow" if ok else "deny",
            "protected_action_completed": str(ok).lower(), "latency_ms": latency_ms,
            "notes": f"token_source={provider.mode}; variant={args.variant}" if args.config == "dpop"
                     else f"token_source={provider.mode}",
        })
        rows.append(row)
        if i % 10 == 0:
            print(f"trial {i}/{args.trials}: successes so far = {sum(r['protected_action_completed']=='true' for r in rows)}")
    write_rows(args.out, rows)


if __name__ == "__main__":
    main()
