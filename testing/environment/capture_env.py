"""Phase 1 environment manifest (blueprint §5.3). Stdlib only.
Usage: python environment/capture_env.py [--repo <path>] [--out environment/manifest.json]
Captures OS/CPU/RAM/Python/Java/git/Docker/Maven/clock-sync. Missing tools are recorded
as null — never guessed. Versions must be pinned elsewhere (compose/pom/requirements).
"""
import argparse
import ctypes
import datetime as dt
import json
import os
import platform
import shutil
import subprocess
import sys


def run(cmd, timeout=8):
    try:
        r = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout)
        return (r.stdout or r.stderr).strip().splitlines()[0] if (r.stdout or r.stderr).strip() else None
    except Exception:
        return None


def ram_gb():
    if os.name == "nt":
        try:
            class MS(ctypes.Structure):
                _fields_ = [("dwLength", ctypes.c_ulong), ("dwMemoryLoad", ctypes.c_ulong),
                            ("ullTotalPhys", ctypes.c_ulonglong), ("ullAvailPhys", ctypes.c_ulonglong),
                            ("ullTotalPageFile", ctypes.c_ulonglong), ("ullAvailPageFile", ctypes.c_ulonglong),
                            ("ullTotalVirtual", ctypes.c_ulonglong), ("ullAvailVirtual", ctypes.c_ulonglong),
                            ("ullAvailExtendedVirtual", ctypes.c_ulonglong)]
            m = MS(); m.dwLength = ctypes.sizeof(MS)
            ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m))
            return round(m.ullTotalPhys / 1e9, 1)
        except Exception:
            return None
    return None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--repo", default=".")
    ap.add_argument("--out", default=os.path.join(os.path.dirname(__file__), "manifest.json"))
    args = ap.parse_args()
    _gh = run(["git", "-C", args.repo, "rev-parse", "HEAD"])
    git_hash = _gh if _gh and "fatal" not in _gh else "not-a-git-repo-or-no-commits"
    manifest = {
        "captured_at_utc": dt.datetime.now(dt.timezone.utc).isoformat(),
        "os": platform.platform(),
        "cpu": platform.processor() or None,
        "cpu_count": os.cpu_count(),
        "ram_gb": ram_gb(),
        "python": sys.version.split()[0],
        "java_version_output": run(["java", "-version"]) if shutil.which("java") else None,
        "maven": run(["mvn", "-version"]) if shutil.which("mvn") else None,
        "docker": run(["docker", "--version"]) if shutil.which("docker") else None,
        "docker_compose": run(["docker", "compose", "version"]) if shutil.which("docker") else None,
        "git_commit": git_hash,
        "clock_offset_note": "same-host lab: client/server share local clock; NTP sync to be confirmed per host (w32tm query on Windows)",
        "time_sync_check": run(["w32tm", "/query", "/status"]) if os.name == "nt" else None,
        "notes": "Fill Spring Boot/Keycloak/Redis/Python package versions from pom.xml, compose pins, requirements.txt at run time. Never :latest.",
    }
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(manifest, f, indent=2)
    print(json.dumps(manifest, indent=2))


if __name__ == "__main__":
    main()
