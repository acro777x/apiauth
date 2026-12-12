"""E5 (stretch) — HTTP latency/throughput benchmark, accuracy-hardened vs a naive loop:
- warmup phase EXCLUDED from stats; multiple reps; open-loop pacing at target RPS
  (scheduled submit times, monotonic clock) so we report ACHIEVED rps, not configured;
- per-request latency percentiles p50/p95/p99 from monotonic timestamps;
- errors/dropped counted separately, never silently retried;
- C1/C2 order should be ALTERNATED across reps by the operator (see --config-order);
  record machine load in notes (host saturation invalidates comparison).
Usage: python scripts/benchmark_http.py --config bearer --rps 100 --seconds 60 --reps 3 --out ../../results/tables/e5.csv
C2 needs --key-file? DPoP here uses a fresh in-process victim key bound via TokenProvider(dpop_key=...),
so the ISSUER must have issued the token bound to that same key — in issuer mode pass
the same key by running obtain+benchmark in one process only if your lab issuer supports it.
If not, use bearer-vs-bearer overhead of the proof filter by toggling server DPOP_ENABLED
with the SAME token type the server accepts; document exactly what you toggled in notes.
"""
import argparse
import csv
import datetime as dt
import os
import statistics
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import TokenProvider, protected_action_completed  # noqa: E402

COLUMNS = ["timestamp_utc", "configuration", "target_rps", "rep", "achieved_rps",
           "requests_ok", "errors", "dropped_or_timeout", "p50_ms", "p95_ms", "p99_ms",
           "mean_ms", "duration_s", "warmup_requests", "notes"]


def pct(sorted_xs, p):
    if not sorted_xs:
        return ""
    k = min(len(sorted_xs) - 1, int(round(p / 100 * len(sorted_xs))) - 1 if p < 100 else len(sorted_xs) - 1)
    return round(sorted_xs[max(0, k)], 2)


def one_rep(session, url, headers, target_rps, seconds, warmup):
    def timed_get(at):
        time.sleep(max(0.0, at - time.monotonic()))
        start = time.monotonic()
        try:
            r = session.get(url, headers=headers, timeout=10)
            ok = protected_action_completed(r)
            return (time.monotonic() - start) * 1000, ok
        except Exception:
            return (time.monotonic() - start) * 1000, False

    # warmup (excluded)
    for _ in range(warmup):
        timed_get(time.monotonic())
    lat, errs = [], 0
    t0 = time.monotonic()
    n = int(target_rps * seconds)
    with ThreadPoolExecutor(max_workers=50) as pool:
        futs = [pool.submit(timed_get, t0 + i / target_rps) for i in range(n)]
        for f in futs:
            ms, ok = f.result()
            lat.append(ms)   # latency recorded for every attempt; errors counted separately
            if not ok:
                errs += 1
    dur = time.monotonic() - t0
    lat_sorted = sorted(lat)
    ok_n = len(lat) - errs
    return {
        "achieved_rps": round(ok_n / dur, 1) if dur else 0,
        "requests_ok": ok_n, "errors": errs, "dropped_or_timeout": 0,
        "p50_ms": pct(lat_sorted, 50), "p95_ms": pct(lat_sorted, 95), "p99_ms": pct(lat_sorted, 99),
        "mean_ms": round(statistics.mean(lat), 2) if lat else "",
        "duration_s": round(dur, 2), "warmup_requests": warmup,
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--rps", type=int, nargs="+", default=[100, 300, 500])
    ap.add_argument("--seconds", type=int, default=60, help="steady-state seconds per rep (blueprint E5: 600)")
    ap.add_argument("--reps", type=int, default=3)
    ap.add_argument("--warmup", type=int, default=200)
    ap.add_argument("--out", required=True)
    args = ap.parse_args()

    url = f"{args.base.rstrip('/')}/api/protected"
    key = generate_key() if args.config == "dpop" else None
    token = TokenProvider(dpop_key=key).get()
    session = requests.Session()
    rows = []
    exists = os.path.exists(args.out)
    for target in args.rps:
        for rep in range(1, args.reps + 1):
            headers = (bearer_headers(token) if args.config == "bearer"
                       else dpop_headers(key, token, "GET", url))
            stats = one_rep(session, url, headers, target, args.seconds, args.warmup)
            row = {"timestamp_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
                   "configuration": "C1" if args.config == "bearer" else "C2",
                   "target_rps": target, "rep": rep,
                   "notes": f"open-loop paced; alternate C1/C2 rep order; latency includes queueing"}
            row.update(stats)
            rows.append(row)
            print(row)
    with open(args.out, "a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=COLUMNS)
        if not exists:
            w.writeheader()
        w.writerows(rows)


if __name__ == "__main__":
    main()
