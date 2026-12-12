"""E4 / TC-08 — HTTP revocation delay (control for E3).
Revoke, then poll protected endpoint every 100 ms; delay = first denylist-caused
rejection - server-side revocation timestamp. Resolution = polling interval.
Usage: python scripts/http_revocation_poll.py --config bearer --runs 30 --out ../../data/raw/e4.csv
"""
import argparse
import datetime as dt
import os
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import TokenProvider, base_row, new_run_id, now_utc, protected_action_completed, write_rows  # noqa: E402


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--runs", type=int, default=30)
    ap.add_argument("--poll-ms", type=int, default=100)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    http_base = args.base.rstrip("/")
    key = generate_key() if args.config == "dpop" else None
    provider = TokenProvider(dpop_key=key)
    configuration = "C1" if args.config == "bearer" else "C2"

    def hdrs(token, method, url):
        return bearer_headers(token) if args.config == "bearer" else dpop_headers(key, token, method, url)

    rows = []
    for idx in range(1, args.runs + 1):
        run_id = new_run_id()
        token = provider.get()
        url = f"{http_base}/api/protected"
        r = requests.get(url, headers=hdrs(token, "GET", url), timeout=10)
        if not protected_action_completed(r):
            raise RuntimeError(f"run {idx}: pre-revocation control failed (status={r.status_code}) — abort")
        logout_url = f"{http_base}/auth/logout"
        resp = requests.post(logout_url, headers=hdrs(token, "POST", logout_url), timeout=10)
        resp.raise_for_status()
        t_rev_s = resp.json()["revocation_timestamp_utc"]
        t_rev = dt.datetime.fromisoformat(t_rev_s.replace("Z", "+00:00"))

        first_reject_at, delay, status = None, None, None
        t_end = time.monotonic() + 10
        while time.monotonic() < t_end:
            r = requests.get(url, headers=hdrs(token, "GET", url), timeout=10)
            status = r.status_code
            if r.status_code == 401:
                first_reject_at = dt.datetime.now(dt.timezone.utc)
                delay = (first_reject_at - t_rev).total_seconds()
                break
            time.sleep(args.poll_ms / 1000.0)

        row = base_row("E4", run_id, configuration, "TC-08")
        row.update({
            "trial_id": idx, "client_role": "revoked-owner", "endpoint_or_ws_path": "/api/protected",
            "request_method": "GET", "token_type": args.config, "token_validity_state": "revoked",
            "dpop_enabled": str(args.config == "dpop").lower(),
            "revocation_event_id": resp.json().get("revoked_jti", ""), "revocation_timestamp_utc": t_rev_s,
            "request_sent_timestamp_utc": first_reject_at.isoformat() if first_reject_at else "",
            "authorization_decision": "deny" if first_reject_at else "allow",
            "http_status": status if status is not None else "",
            "protected_action_completed": "false" if first_reject_at else "true",
            "survival_seconds": round(delay, 3) if delay is not None else "",
            "notes": f"poll_interval_ms={args.poll_ms}; delay=first_401-revocation; token_source={provider.mode}",
        })
        rows.append(row)
        print(f"run {idx}/{args.runs}: delay={row['survival_seconds']}s status={status}")
        write_rows(args.out, [row])


if __name__ == "__main__":
    main()
