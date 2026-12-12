"""Known-answer tests for scripts/analyze_results.py (Wilson + Kaplan-Meier)."""
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent.parent / "scripts"))

from analyze_results import km_median, quartiles, wilson  # noqa: E402


def test_wilson_known_values():
    # 0/100 -> upper bound ~3.6%; 100/100 -> lower ~96.4%; 50/100 -> ~40.4..59.6%
    lo, hi = wilson(0, 100)
    assert lo == 0.0 and abs(hi - 0.036) < 0.002
    lo, hi = wilson(100, 100)
    assert abs(lo - 0.964) < 0.002 and hi == 1.0
    lo, hi = wilson(50, 100)
    assert abs(lo - 0.404) < 0.002 and abs(hi - 0.596) < 0.002
    assert wilson(0, 0) == (0.0, 0.0)


def test_km_median_with_censoring():
    # 10 runs: events at 1..5s, 5 censored at 120s cap -> KM median is 5 (S drops to .5 at 5th event)
    times = [1, 2, 3, 4, 5] + [120] * 5
    cens = [False] * 5 + [True] * 5
    assert km_median(times, cens) == 5
    # majority censored -> not reached
    assert km_median([2, 120, 120, 120], [False, True, True, True]) is None


def test_quartiles_interpolated():
    q1, med, q3 = quartiles([1, 2, 3, 4])
    assert (q1, med, q3) == (1.75, 2.5, 3.25)
