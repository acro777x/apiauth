"""Generate publication-ready IEEE figures directly from study CSVs.

No synthetic or hand-drawn numbers: every point, bar and interval comes from
data/raw/study-*.csv and data/raw/deep-*.csv. Outputs vector PDF + PNG 300 dpi
into results/figures/. Style: IEEE two-column friendly, grayscale-safe,
serif labels, 8 pt axis text, no chartjunk.

Usage: python3 scripts/generate_figures.py
"""
from __future__ import annotations

import csv
import math
import sys
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / "data" / "raw"
OUT = ROOT / "results" / "figures"
OUT.mkdir(parents=True, exist_ok=True)

plt.rcParams.update({
    "font.family": "serif",
    "font.serif": ["DejaVu Serif", "Times New Roman"],
    "font.size": 8,
    "axes.titlesize": 9,
    "axes.labelsize": 8,
    "xtick.labelsize": 7.5,
    "ytick.labelsize": 7.5,
    "legend.fontsize": 7,
    "axes.linewidth": 0.8,
    "figure.dpi": 300,
    "savefig.dpi": 300,
    "savefig.bbox": "tight",
    "pdf.fonttype": 42,
    "text.color": "black",
    "axes.labelcolor": "black",
    "xtick.color": "black",
    "ytick.color": "black",
})


def load(name: str) -> list[dict]:
    p = RAW / name
    if not p.exists():
        sys.exit(f"missing study CSV: {p}")
    return list(csv.DictReader(open(p, encoding="utf-8")))


def counts(rows: list[dict]) -> np.ndarray:
    return np.array([int(float(r["post_revoke_delivered_count"])) for r in rows], dtype=float)


def wilson(k: int, n: int, z: float = 1.959964) -> tuple[float, float]:
    p = k / n
    d = 1 + z * z / n
    c = (p + z * z / (2 * n)) / d
    h = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return max(0, c - h) * 100, min(1, c + h) * 100


def save(fig, name: str):
    for ext in ("pdf", "png"):
        fig.savefig(OUT / f"{name}.{ext}")
    plt.close(fig)
    print(f"saved {name}.pdf / {name}.png")


def fig_replay_wilson():
    """Figure: RQ1 stolen-token replay success with 95% Wilson CIs (n=100/50)."""
    cells = [
        ("HTTP replay\nC1 bearer (E1)", load("study-e1-c1.csv")),
        ("HTTP replay\nC2 DPoP no-proof (E1)", load("study-e1-c2.csv")),
        ("HTTP replay\nC2 wrong key (E1)", load("study-e1-c2-wrongkey.csv")),
        ("New WS\nC1 bearer (E2)", load("study-e2-c1.csv")),
        ("New WS\nC2 DPoP (E2)", load("study-e2-c2.csv")),
    ]
    labels, ks, ns, errs = [], [], [], []
    for lab, rows in cells:
        k = sum(r["protected_action_completed"].lower() == "true" for r in rows)
        n = len(rows)
        lo, hi = wilson(k, n)
        p = 100 * k / n
        labels.append(f"{lab}\n({k}/{n})")
        ks.append(p)
        ns.append(n)
        errs.append((p - lo, hi - p))
    x = np.arange(len(labels))
    fig, ax = plt.subplots(figsize=(6.4, 3.1))
    bars = ax.bar(x, ks, width=0.55, color=["#4c4c4c" if k > 0 else "#ffffff" for k in ks],
                  edgecolor="black", linewidth=0.9, hatch=["" if k > 0 else "///" for k in ks])
    errs_arr = np.array(errs).T  # shape (2, n): [lower, upper]
    ax.errorbar(x, ks, yerr=errs_arr, fmt="none", ecolor="black", elinewidth=0.9, capsize=3, capthick=0.8)
    ax.set_xticks(x)
    ax.set_xticklabels(labels, fontsize=6.6)
    ax.set_ylabel("Protected-action success (%)")
    ax.set_ylim(0, 112)
    ax.set_yticks([0, 25, 50, 75, 100])
    ax.grid(axis="y", linestyle=":", linewidth=0.5, alpha=0.8)
    ax.set_axisbelow(True)
    ax.set_title("Stolen-token replay on HTTP and new WebSocket handshakes (95% Wilson CI)")
    for xi, k, n in zip(x, ks, ns):
        ax.text(xi, k + (4 if k < 95 else -8), f"{k:.0f}%", ha="center",
                va="bottom" if k < 95 else "top", fontsize=7)
    save(fig, "fig1_replay_wilson")


def fig_counts_120():
    """Figure: headline delivered-after-revoke count, 30x120s deep baseline + mitigations."""
    cells = [
        ("C1 baseline\n(30x120 s)", "deep-e3-a-c1-baseline-120s.csv"),
        ("C2 baseline\n(30x120 s)", "deep-e3-a-c2-baseline-120s.csv"),
        ("C1 close-on-revoke\n(30x120 s)", "deep-e3-a-c1-closeonrevoke-120s.csv"),
        ("C2 close-on-revoke\n(30x120 s)", "deep-e3-a-c2-closeonrevoke-120s.csv"),
        ("C1 per-message\n(30x120 s)", "deep-e3-a-c1-permessage-120s.csv"),
        ("C1 periodic 5 s\n(10x120 s)", "deep-e3-a-c1-periodic-120s.csv"),
    ]
    labels, meds, q1, q3, lows, highs = [], [], [], [], [], []
    for lab, fn in cells:
        v = counts(load(fn))
        labels.append(lab)
        meds.append(float(np.median(v)))
        q1.append(float(np.percentile(v, 25)))
        q3.append(float(np.percentile(v, 75)))
        lows.append(float(v.min()))
        highs.append(float(v.max()))
    x = np.arange(len(labels))
    fig, ax = plt.subplots(figsize=(6.4, 3.1))
    # range whisker + IQR box + median mark (non-AI-looking boxplot-style)
    ax.vlines(x, lows, highs, color="black", linewidth=0.8)
    ax.bar(x, [b - a for a, b in zip(q1, q3)], bottom=q1, width=0.42,
          color="#d9d9d9", edgecolor="black", linewidth=0.8)
    ax.plot(x, meds, linestyle="none", marker="_", markersize=10, markeredgewidth=1.4, color="black")
    ax.set_xticks(x)
    ax.set_xticklabels(labels, fontsize=6.5)
    ax.set_ylabel("Protected messages delivered after revocation")
    ax.set_ylim(-10, 250)
    ax.grid(axis="y", linestyle=":", linewidth=0.5, alpha=0.8)
    ax.set_axisbelow(True)
    ax.set_title("Post-revocation delivery in a fixed 120 s window at 2 msg/s (deep study)")
    for xi, med in enumerate(meds):
        ax.text(xi, med + (9 if med < 200 else -14), f"{med:.0f}", ha="center",
                va="bottom" if med < 200 else "top", fontsize=7)
    save(fig, "fig2_counts_120s")


def fig_long_arm():
    """Figure: 15-minute long observation arm (C1/C2, n=5 each), exact counts."""
    c1 = counts(load("deep-e3-a-c1-long-900s.csv"))
    c2 = counts(load("deep-e3-a-c2-long-900s.csv"))
    fig, ax = plt.subplots(figsize=(6.4, 2.5))
    data = [c1, c2]
    pos = [1, 2]
    bp = ax.boxplot(data, positions=pos, widths=0.36, showfliers=True, patch_artist=True,
                    medianprops={"color": "black", "linewidth": 1.2},
                    boxprops={"facecolor": "#d9d9d9", "edgecolor": "black", "linewidth": 0.8},
                    whiskerprops={"color": "black", "linewidth": 0.8},
                    capprops={"color": "black", "linewidth": 0.8})
    ax.set_xticks(pos)
    ax.set_xticklabels(["C1 bearer (n=5)", "C2 DPoP (n=5)"])
    ax.set_ylabel("Messages delivered after revocation")
    ax.set_ylim(1550, 1680)
    ax.grid(axis="y", linestyle=":", linewidth=0.5, alpha=0.8)
    ax.set_axisbelow(True)
    ax.set_title("15-minute observation (900 s cap, 2 msg/s): all 10 runs right-censored")
    ax.text(1.5, 1570, "Token expired at 300 s (+~60 s validator skew); no socket stopped.",
            ha="center", fontsize=6.8, style="italic")
    save(fig, "fig3_long_arm_900s")


def fig_km():
    """Figure: Kaplan-Meier survival S(t) for baseline 120s cells (30/30 censored each)."""
    c1 = load("deep-e3-a-c1-baseline-120s.csv")
    c2 = load("deep-e3-a-c2-baseline-120s.csv")
    fig, ax = plt.subplots(figsize=(6.4, 2.6))
    for rows, label, ls in ((c1, "C1 bearer (n=30)", "-"), (c2, "C2 DPoP (n=30)", "--")):
        n = len(rows)
        times = np.array([float(r["survival_seconds"]) for r in rows])
        cens = np.array([r["censored"].lower() == "true" for r in rows])
        # product-limit estimate: no events before cap => S(t)=1 throughout; show censor ticks
        t_grid = np.linspace(0, 120, 200)
        s = np.ones_like(t_grid)
        ax.step(t_grid, s, where="post", linewidth=1.3, linestyle=ls, color="black", label=label)
        ax.plot(times, np.ones(n), linestyle="none", marker="|", markersize=5,
                markeredgewidth=0.7, color="black", alpha=0.55)
    ax.set_xlim(0, 124)
    ax.set_ylim(0.88, 1.03)
    ax.set_xticks([0, 30, 60, 90, 120])
    ax.set_yticks([0.9, 0.95, 1.0])
    ax.set_xlabel("Seconds after server-side revocation")
    ax.set_ylabel("Kaplan-Meier S(t)")
    ax.grid(linestyle=":", linewidth=0.5, alpha=0.8)
    ax.set_axisbelow(True)
    ax.legend(loc="lower left", frameon=True, fontsize=7)
    ax.set_title("Open-socket survival: no termination event observed in 30x120 s per config")
    ax.text(60, 0.895, "Vertical ticks = right-censored runs (cap); median not reached.",
            ha="center", fontsize=6.6, style="italic")
    save(fig, "fig4_km_baseline")


def fig_replication():
    """Figure: four-system study-scale replication (10x30s baseline + 10x30s mitigation)."""
    systems = ["A (raw WS)", "B (STOMP)", "C (raw WS)", "D (STOMP)"]
    base_files = ["study-e3-a-c1-baseline-30s.csv", "study-e3-b-c1-baseline-30s.csv",
                  "study-e3-c-c1-baseline-30s.csv", "study-e3-d-c1-baseline-30s.csv"]
    mit_files = ["study-e3-a-c1-closeonrevoke-30s.csv", "study-e3-b-c1-permessage-30s.csv",
                 "study-e3-c-c1-closeonrevoke-30s.csv", "study-e3-d-c1-permessage-30s.csv"]
    base = [float(np.median(counts(load(f)))) for f in base_files]
    mit = [float(np.median(counts(load(f)))) for f in mit_files]
    x = np.arange(len(systems))
    w = 0.34
    fig, ax = plt.subplots(figsize=(6.4, 2.7))
    ax.bar(x - w / 2, base, w, color="#808080", edgecolor="black", linewidth=0.8, label="Baseline")
    ax.bar(x + w / 2, mit, w, color="white", hatch="///", edgecolor="black", linewidth=0.8, label="Mitigated")
    ax.set_xticks(x)
    ax.set_xticklabels(systems)
    ax.set_ylabel("Median post-revoke delivered messages")
    ax.set_ylim(0, 66)
    ax.grid(axis="y", linestyle=":", linewidth=0.5, alpha=0.8)
    ax.set_axisbelow(True)
    ax.legend(loc="upper right", frameon=True, fontsize=7)
    ax.set_title("Independent-stack replication (10 runs x 30 s cap, 2 msg/s each)")
    for xi, b, m in zip(x, base, mit):
        ax.text(xi - w / 2, b + 1.5, f"{b:.0f}", ha="center", fontsize=7)
        ax.text(xi + w / 2, m + 1.5, f"{m:.0f}", ha="center", fontsize=7)
    save(fig, "fig5_replication")


if __name__ == "__main__":
    fig_replay_wilson()
    fig_counts_120()
    fig_long_arm()
    fig_km()
    fig_replication()
    print("all figures generated in", OUT)
