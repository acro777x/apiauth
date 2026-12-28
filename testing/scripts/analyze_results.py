"""Analyze raw experiment CSVs (blueprint §9-10). Stdlib only.
- Binary E1/E2/E6: successes/denominator + 95% Wilson interval (never % alone).
- E3 survival: uncensored median/IQR/range + censored count + Kaplan-Meier median
  (more accurate than raw median when runs hit the 120 s cap).
- E4 delay (stored in survival_seconds by http_revocation_poll.py): median/IQR/range.
Usage: python scripts/analyze_results.py data/raw/e1.csv data/raw/e3.csv ...
Writes nothing; prints a report. Raw CSVs are never modified.
"""
import argparse
import csv
import math
import statistics
import sys
from collections import defaultdict
from pathlib import Path


def wilson(k: int, n: int, z: float = 1.959964) -> tuple[float, float]:
    if n == 0:
        return (0.0, 0.0)
    p = k / n
    denom = 1 + z * z / n
    centre = (p + z * z / (2 * n)) / denom
    half = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / denom
    return (max(0.0, centre - half), min(1.0, centre + half))


def quartiles(xs: list[float]) -> tuple[float, float, float]:
    if not xs:
        return (float("nan"),) * 3
    s = sorted(xs)
    def q(frac):
        pos = frac * (len(s) - 1)
        lo, hi = math.floor(pos), math.ceil(pos)
        return s[lo] if lo == hi else s[lo] * (hi - pos) + s[hi] * (pos - lo)
    return (q(0.25), q(0.5), q(0.75))


def km_median(times: list[float], censored: list[bool]) -> float | None:
    """Kaplan-Meier median survival; None if S(t) never drops to 0.5 (report as not reached)."""
    pairs = sorted(zip(times, censored))
    at_risk, s = len(pairs), 1.0
    i = 0
    while i < len(pairs):
        t = pairs[i][0]
        events = sum(1 for tt, c in pairs if tt == t and not c)
        leaving = sum(1 for tt, c in pairs if tt == t)
        if events:
            s *= (1 - events / at_risk)
            if s <= 0.5:
                return t
        at_risk -= leaving
        i += leaving
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("csvs", nargs="+")
    args = ap.parse_args()
    rows = []
    for path in args.csvs:
        with open(path, newline="", encoding="utf-8") as f:
            rows.extend(csv.DictReader(f))
    if not rows:
        sys.exit("no rows found")

    print(f"total rows: {len(rows)}")

    # Binary cells: E1/E2/E6 and any row with protected_action_completed set
    cells = defaultdict(lambda: [0, 0])
    for r in rows:
        if r.get("experiment_id") in ("", "E3", "E4"):
            continue
        key = (r.get("experiment_id"), r.get("configuration"), r.get("test_case_id"))
        cells[key][1] += 1
        if r.get("protected_action_completed", "").lower() == "true":
            cells[key][0] += 1
    if cells:
        print("\n== Binary outcomes (protected-action completions) ==")
        for key in sorted(cells):
            k, n = cells[key]
            lo, hi = wilson(k, n)
            print(f"{key}: {k}/{n} = {100*k/n:.1f}%  (95% Wilson CI {100*lo:.1f}%..{100*hi:.1f}%)")

    # Cell-aware grouping (bottleneck audit 27 Dec, Step 37): never silently merge
    # 30s vs 120s caps, baseline vs mitigated modes, or different systems.
    for exp, label in (("E3", "revocation survival (s)"), ("E3-STOMP", "revocation survival (s)"),
                       ("E3-GAO", "revocation survival (s)"), ("E3-REALTIME", "revocation survival (s)"),
                       ("E4", "HTTP revocation delay (s)")):
        sub = [r for r in rows if r.get("experiment_id") == exp and r.get("survival_seconds") not in ("", None)]
        by_cell = defaultdict(list)
        for r in sub:
            # infer cap from survival + censored flags when available, so a single
            # CSV can flag its own window length; analyse one cell CSV at a time too.
            cap = "cap?"
            if sub:
                max_t = max(float(r["survival_seconds"]) for r in sub)
                # choose the smallest cap >= max observed censored survival
                # (e.g. 119.4s -> 120s, NOT 900s), display-only grouping key
                for cand in (10.0, 30.0, 120.0, 900.0):
                    if cand >= max_t + 0.6:
                        cap = f"{int(cand)}s"
                        break
                else:
                    cap = f">{int(max_t)}s?"
            key = (r.get("configuration"), r.get("test_case_id"), cap)
            by_cell[key].append(r)
        if not by_cell:
            continue
        print(f"\n== {exp} {label} ==")
        for key in sorted(by_cell, key=lambda k: str(k)):
            rs = by_cell[key]
            times = [float(r["survival_seconds"]) for r in rs]
            cens = [str(r.get("censored") or r.get("Censored") or "false").lower() == "true" for r in rs]
            unc = [t for t, c in zip(times, cens) if not c]
            q1, med, q3 = quartiles(unc)
            km = km_median(times, cens)
            print(f"cell {key}: n={len(rs)} censored={sum(cens)} uncensored={len(unc)}")
            if unc:
                print(f"   uncensored median={med:.2f}s IQR=[{q1:.2f},{q3:.2f}] range=[{min(unc):.2f},{max(unc):.2f}]")
            km_text = f"{km:.2f}s" if km is not None else f"not reached (>{max(times):.1f}s, majority censored)"
            print(f"   Kaplan-Meier median: {km_text}")
            # Headline metric upgrade: exact post-revocation delivered-message COUNT
            # in the fixed window (uncensored even when survival time is censored).
            counts = []
            for r in rs:
                v = r.get("post_revoke_delivered_count")
                if v not in ("", None):
                    try:
                        counts.append(int(float(v)))
                    except ValueError:
                        pass
            if counts:
                cq1, cmed, cq3 = quartiles([float(c) for c in counts])
                print(f"   HEADLINE delivered-after-revoke count: median={cmed:.0f} IQR=[{cq1:.0f},{cq3:.0f}] range=[{min(counts)},{max(counts)}] n={len(counts)} runs")
            if any(cens):
                print(f"   NOTE: {sum(cens)} censored runs report survival >={max(times):.1f}s (cap), not exact values.")


if __name__ == "__main__":
    main()
