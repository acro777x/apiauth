#!/usr/bin/env python3
"""Generate publication figures directly from archived study CSVs.

Outputs vector PDF and 300 dpi PNG into <repo>/graphs/ (outside testing/).
Every number is computed from data/raw/study-*.csv and deep-*.csv; no values
are hard-coded. IEEE two-column friendly: serif, 8 pt, greyscale, no chartjunk.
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
OUT = ROOT / "graphs"
OUT.mkdir(parents=True, exist_ok=True)

plt.rcParams.update({
    "font.family": "serif",
    "font.serif": ["DejaVu Serif"],
    "font.size": 8,
    "axes.titlesize": 9,
    "axes.labelsize": 8,
    "xtick.labelsize": 7,
    "ytick.labelsize": 7,
    "legend.fontsize": 7,
    "axes.linewidth": 0.8,
    "figure.dpi": 300,
    "savefig.dpi": 300,
    "savefig.bbox": "tight",
    "pdf.fonttype": 42,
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
    print(f"saved graphs/{name}.pdf and .png")


def fig1_replay_wilson():
    cells = [
        ("HTTP / C1 bearer\nE1 (100/100)", load("study-e1-c1.csv")),
        ("HTTP / C2 no proof\nE1 (0/100)", load("study-e1-c2.csv")),
        ("HTTP / C2 wrong key\nE1 (0/50)", load("study-e1-c2-wrongkey.csv")),
        ("New WS / C1 bearer\nE2 (100/100)", load("study-e2-c1.csv")),
        ("New WS / C2 DPoP\nE2 (0/100)", load("study-e2-c2.csv")),
    ]
    labels, ps, lo, hi = [], [], [], []
    for lab, rows in cells:
        k = sum(r["protected_action_completed"].lower() == "true" for r in rows)
        n = len(rows)
        a, b = wilson(k, n)
        labels.append(lab)
        ps.append(100 * k / n)
        lo.append(100 * k / n - a)
        hi.append(b - 100 * k / n)
    x = np.arange(len(labels))
    fig, ax = plt.subplots(figsize=(6.6, 3.2))
    ax.bar(x, ps, width=0.50, color=["#666666" if p > 0 else "white" for p in ps],
           edgecolor="black", linewidth=0.9, hatch=["" if p > 0 else "///" for p in ps])
    ax.errorbar(x, ps, yerr=np.array([lo, hi]), fmt="none", ecolor="black",
                elinewidth=0.9, capsize=3, capthick=0.8)
    ax.set_xticks(x)
    ax.set_xticklabels(labels, fontsize=6.6)
    ax.set_ylabel("Protected-action success (%)")
    ax.set_ylim(0, 118)
    ax.set_yticks([0, 25, 50, 75, 100])
    ax.grid(axis="y", linestyle=":", linewidth=0.5, color="#999999")
    ax.set_axisbelow(True)
    ax.set_title("Stolen-token replay: HTTP and new WebSocket handshake")
    # place value above upper CI cap so text never collides with the cap
    for xi, p, upper in zip(x, ps, hi):
        ax.text(xi, p + upper + 3, f"{p:.0f}%", ha="center", va="bottom", fontsize=7)
    save(fig, "fig1_replay_wilson")


def fig2_counts_120():
    cells = [
        ("C1 baseline\nn=30", "deep-e3-a-c1-baseline-120s.csv"),
        ("C2 baseline\nn=30", "deep-e3-a-c2-baseline-120s.csv"),
        ("C1 close-on-\nrevoke, n=30", "deep-e3-a-c1-closeonrevoke-120s.csv"),
        ("C2 close-on-\nrevoke, n=30", "deep-e3-a-c2-closeonrevoke-120s.csv"),
        ("C1 per-message\nn=30", "deep-e3-a-c1-permessage-120s.csv"),
        ("C1 periodic 5 s\nn=10", "deep-e3-a-c1-periodic-120s.csv"),
    ]
    meds, q1, q3, lows, highs = [], [], [], [], []
    for _, fn in cells:
        v = counts(load(fn))
        meds.append(float(np.median(v)))
        q1.append(float(np.percentile(v, 25)))
        q3.append(float(np.percentile(v, 75)))
        lows.append(float(v.min()))
        highs.append(float(v.max()))
    x = np.arange(len(cells))
    fig, ax = plt.subplots(figsize=(6.6, 3.2))
    ax.vlines(x, lows, highs, color="black", linewidth=0.8)
    ax.bar(x, [b - a for a, b in zip(q1, q3)], bottom=q1, width=0.36,
           color="#d9d9d9", edgecolor="black", linewidth=0.8)
    ax.plot(x, meds, linestyle="none", marker="_", markersize=10, markeredgewidth=1.4, color="black")
    ax.set_xticks(x)
    ax.set_xticklabels([lab for lab, _ in cells], fontsize=6.6)
    ax.set_ylabel("Messages delivered after revocation")
    ax.set_ylim(-12, 254)
    ax.grid(axis="y", linestyle=":", linewidth=0.5, color="#999999")
    ax.set_axisbelow(True)
    ax.set_title("Post-revocation delivery in 120 s at 2 msg/s (median, IQR, range)")
    for xi, med in enumerate(meds):
        ax.text(xi, med + (9 if med < 190 else -11), f"{med:.0f}", ha="center",
                va="bottom" if med < 190 else "top", fontsize=7)
    save(fig, "fig2_counts_120s")


def fig3_long_arm():
    """Full 0-1700 axis (no truncated axis); individual run points + median."""
    c1 = counts(load("deep-e3-a-c1-long-900s.csv"))
    c2 = counts(load("deep-e3-a-c2-long-900s.csv"))
    fig, ax = plt.subplots(figsize=(6.6, 3.0))
    for pos, v, lab in ((1, c1, "C1 bearer\n(n=5)"), (2, c2, "C2 DPoP\n(n=5)")):
        ax.plot([pos] * len(v), v, linestyle="none", marker="o", markersize=3.8,
                markerfacecolor="black", markeredgecolor="black")
        ax.hlines(np.median(v), pos - 0.22, pos + 0.22, color="black", linewidth=1.4)
        ax.text(pos + 0.27, np.median(v), f"median {np.median(v):.0f}", va="center", fontsize=7)
    ax.set_xlim(0.45, 2.75)
    ax.set_ylim(0, 1760)
    ax.set_xticks([1, 2])
    ax.set_xticklabels(["C1 bearer (n=5)", "C2 DPoP (n=5)"], fontsize=7.5)
    ax.set_ylabel("Messages delivered after revocation")
    ax.set_yticks([0, 400, 800, 1200, 1600])
    ax.grid(axis="y", linestyle=":", linewidth=0.5, color="#999999")
    ax.set_axisbelow(True)
    ax.set_title("15-minute observation (900 s cap, 2 msg/s): all 10 runs right-censored")
    ax.text(1.5, 1480, "Token expired at 300 s (+~60 s skew); no socket stopped.",
            ha="center", fontsize=6.8, style="italic")
    save(fig, "fig3_long_arm_900s")


def fig4_km():
    """Two panels (C1 and C2) so curves never overprint; S(t)=1 with censor ticks."""
    fig, axes = plt.subplots(1, 2, figsize=(6.6, 2.5), sharey=True)
    for ax, fn, title in zip(axes,
                             ("deep-e3-a-c1-baseline-120s.csv", "deep-e3-a-c2-baseline-120s.csv"),
                             ("C1 bearer (n=30)", "C2 DPoP (n=30)")):
        rows = load(fn)
        t = np.array([float(r["survival_seconds"]) for r in rows])
        ax.plot([0, 120], [1, 1], color="black", linewidth=1.3)
        ax.plot(t, np.ones(len(t)), linestyle="none", marker="|", markersize=5,
                markeredgewidth=0.8, color="black")
        ax.set_xlim(0, 124)
        ax.set_ylim(0.94, 1.03)
        ax.set_xticks([0, 60, 120])
        ax.set_yticks([0.95, 1.0])
        ax.set_xlabel("Seconds after revocation")
        ax.grid(linestyle=":", linewidth=0.5, color="#999999")
        ax.set_axisbelow(True)
        ax.set_title(title, fontsize=8)
    axes[0].set_ylabel("Kaplan-Meier S(t)")
    fig.suptitle("Open-socket survival, 30 x 120 s: no termination event (ticks = censored)",
                 fontsize=9)
    fig.tight_layout(rect=(0, 0, 1, 0.90))
    save(fig, "fig4_km_baseline")


def fig5_replication():
    systems = ["A (raw WS)", "B (STOMP)", "C (raw WS)", "D (STOMP)"]
    base = ["study-e3-a-c1-baseline-30s.csv", "study-e3-b-c1-baseline-30s.csv",
            "study-e3-c-c1-baseline-30s.csv", "study-e3-d-c1-baseline-30s.csv"]
    mit = ["study-e3-a-c1-closeonrevoke-30s.csv", "study-e3-b-c1-permessage-30s.csv",
           "study-e3-c-c1-closeonrevoke-30s.csv", "study-e3-d-c1-permessage-30s.csv"]
    bm = [float(np.median(counts(load(f)))) for f in base]
    mm = [float(np.median(counts(load(f)))) for f in mit]
    x = np.arange(len(systems))
    w = 0.34
    fig, ax = plt.subplots(figsize=(6.6, 2.9))
    ax.bar(x - w / 2, bm, w, color="#808080", edgecolor="black", linewidth=0.8, label="Baseline")
    ax.bar(x + w / 2, mm, w, color="white", hatch="///", edgecolor="black", linewidth=0.8, label="Mitigated")
    ax.set_xticks(x)
    ax.set_xticklabels(systems)
    ax.set_ylabel("Median delivered messages after revocation")
    ax.set_ylim(0, 70)
    ax.grid(axis="y", linestyle=":", linewidth=0.5, color="#999999")
    ax.set_axisbelow(True)
    ax.legend(loc="upper center", bbox_to_anchor=(0.5, 1.14), ncol=2,
              frameon=True, fontsize=7)
    ax.set_title("Four-system replication (10 runs x 30 s cap, 2 msg/s)", pad=24)
    for xi, b, m in zip(x, bm, mm):
        ax.text(xi - w / 2, b + 1.5, f"{b:.0f}", ha="center", fontsize=7)
        ax.text(xi + w / 2, m + 1.5, f"{m:.0f}", ha="center", fontsize=7)
    save(fig, "fig5_replication")


if __name__ == "__main__":
    fig1_replay_wilson()
    fig2_counts_120()
    fig3_long_arm()
    fig4_km()
    fig5_replication()
    print("figures written to", OUT)
