"""Fairness manifest — one JSON file proving C1/C2 equivalence per study run.

Logs: git commit, host, TTLs, message rate/cap/resolution, denylist config,
proof window, WS modes, system pins (B/C/D UPSTREAM_PIN files), issuer notes.
Regenerate at the start of every study session and archive with the CSVs:
  python scripts/fairness_manifest.py [--out environment/fairness-manifest.json]
Repo-root detection: walks up from this script looking for .git (works in
testing/scripts/ layout and in the sibling api-auth dev folder via --repo).
"""
import argparse
import datetime as dt
import json
import os
import platform
import shutil
import subprocess
import sys
from pathlib import Path


def git_commit(repo: Path) -> str:
    try:
        r = subprocess.run(["git", "-C", str(repo), "rev-parse", "HEAD"],
                           capture_output=True, text=True, timeout=10)
        out = (r.stdout or "").strip()
        return out if r.returncode == 0 and out and "fatal" not in out else "unknown (not a git checkout)"
    except Exception:
        return "unknown"


def find_repo(start: Path) -> Path:
    for p in [start, *start.parents]:
        if (p / ".git").exists():
            return p
    return start


def read_pin(path: Path) -> str:
    try:
        return path.read_text(encoding="utf-8").strip().splitlines()[1]
    except Exception:
        return "unknown"


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default="")
    ap.add_argument("--out", default="")
    args = ap.parse_args()
    script_dir = Path(__file__).resolve().parent
    repo = Path(args.repo).resolve() if args.repo else find_repo(script_dir)
    # testing/ layout detection for pin files
    testing = repo / "testing" if (repo / "testing").is_dir() else script_dir.parent
    out = Path(args.out) if args.out else script_dir.parent / "environment" / "fairness-manifest.json"
    out.parent.mkdir(parents=True, exist_ok=True)

    def tool_version(cmd):
        if not shutil.which(cmd):
            return None
        try:
            r = subprocess.run([cmd, "--version"], capture_output=True, text=True, timeout=10)
            return ((r.stdout or "") + (r.stderr or "")).strip().splitlines()[0]
        except Exception:
            return None

    manifest = {
        "study_id": "zombie-token-2026",
        "generated_at_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
        "git_commit": git_commit(repo),
        "host": {
            "os": platform.platform(),
            "cpu": platform.processor() or None,
            "cpu_count": os.cpu_count(),
            "python": sys.version.split()[0],
        },
        "tools": {"java_mvn": tool_version("mvn"), "docker": tool_version("docker")},
        "fairness_rule": "C1 vs C2 differ ONLY in DPOP_ENABLED (protection mechanism). Same app commit, host, TTL, denylist, revocation path, message rate, endpoints.",
        "configs": {
            "C1": {"dpop_enabled": False, "token_type": "bearer", "authz_header": "Authorization: Bearer <token>"},
            "C2": {"dpop_enabled": True, "token_type": "dpop-bound", "authz_header": "Authorization: DPoP <token> + DPoP proof header (htm/htu/iat/ath/jti, cnf.jkt check)"},
        },
        "token_ttl": {
            "systemA_config_minutes": 30,
            "lab_issuer_seconds_default": 1800,
            "keycloak_realm": "record exp-iat from a sample token at run start (KC default 300s unless overridden)",
            "effective_expiry_note": "Spring default validator allows ~60s clock skew past exp (LAB_MANUAL Step 30)",
        },
        "experiment_constants": {
            "e3_message_rate_hz": 2.0,
            "e3_measurement_resolution_s": 0.5,
            "e3_cap_seconds_study": 120,
            "e3_headline_metric": "post-revoke delivered-message COUNT in fixed window (uncensored); survival time reported secondarily with censoring",
            "e4_poll_ms": 100,
            "dpop_proof_window_seconds": 300,
            "htu_convention": "http(s)://host/path (DECISIONS 07)",
        },
        "denylist": {
            "type": "in-memory (single replica)",
            "key": "{issuer}:{jti}",
            "ttl": "token exp",
            "durability": "LOST on app restart (restart probe, LAB_MANUAL Step 32)",
            "checked": ["HTTP /api/** (filter)", "/auth/**", "WS handshake", "per-message / periodic modes"],
        },
        "ws_modes": ["baseline", "close-on-revoke", "per-message-check", "periodic-check (System A; app.ws.periodic-seconds default 5)"],
        "system_pins": {
            "A_internal": f"repo commit {git_commit(repo)}",
            "B_callicoder": read_pin(testing / "adopted" / "UPSTREAM_PIN.txt"),
            "C_gaofangyu": read_pin(testing / "adopted" / "system-c" / "UPSTREAM_PIN.txt"),
            "D_buildswitharpit": read_pin(testing / "adopted" / "system-d" / "UPSTREAM_PIN.txt"),
        },
        "issuer": {
            "study": "Keycloak 26.0.1 via docker-compose (realm lab, scripts/setup_keycloak.py) — DPoP cnf binding status: see LAB_MANUAL Step 31",
            "smoke_only": "tools/lab_issuer.py (any password, cnf from proof header thumbprint, signature at token endpoint NOT verified) — never for study numbers",
        },
        "notes": "Regenerate at each study session start; archive with that session's CSVs. Smoke CSVs (smoke-*.csv) are gitignored and must never be mixed with study denominators.",
    }
    out.write_text(json.dumps(manifest, indent=2), encoding="utf-8")
    print(json.dumps(manifest, indent=2))
    print(f"written: {out}", file=sys.stderr)


if __name__ == "__main__":
    main()
