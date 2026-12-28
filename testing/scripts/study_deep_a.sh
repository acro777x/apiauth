#!/usr/bin/env bash
# Deep (rock-solid) System A study — Step 51 upgrade, 28–29 Dec 2026.
# Purpose: replace the scoped 30s n=20 primary cells with the full blueprint
# 30 runs x 120 s cap per config (C1/C2 baseline) + long-observation arm
# 5 runs x 900 s per config + 30 runs x 120 s on close-on-revoke C1/C2,
# per-message-check C1, periodic-check C1 (10 runs x 120 s).
# Total ~3.5-4 h wall clock (baseline 2x30x120s=2h, long arm 2x5x900s=2.5h,
# mitigated cells stop early). No concurrent study jobs; env gate before every cell.
set -euo pipefail
LAB="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$LAB"
export LAB_TOKEN_URL="http://127.0.0.1:8081/realms/lab/protocol/openid-connect/token"
export LAB_CLIENT_ID="api-auth" LAB_CLIENT_SECRET="lab-secret"
export LAB_USERNAME="victim" LAB_PASSWORD="labpass123"
export LAB_USER_VICTIM="victim" LAB_USER_RECIPIENT="recipient"
export LAB_BASE="http://127.0.0.1:8080"

restart_app() { # $1=DPOP_ENABLED $2=WS_MODE $3=PERIODIC_SECONDS
  DPOP_ENABLED="$1" WS_MODE="$2" WS_PERIODIC_SECONDS="${3:-5}" \
    docker compose up -d --force-recreate app >/dev/null 2>&1
  for i in $(seq 1 40); do
    curl -s -m 3 http://127.0.0.1:8080/actuator/health | grep -q UP && break
    sleep 5
  done
  local got
  got="$(docker exec apiauth-app-1 env | grep -E '^DPOP_ENABLED=|^WS_MODE=' | tr '\n' ' ')"
  [[ "$got" == *"DPOP_ENABLED=$1"* && "$got" == *"WS_MODE=$2"* ]] || { echo "FATAL env mismatch: $got" >&2; exit 1; }
  echo "VERIFIED_APP_ENV: $got"
}

run_e3() { python3 "$LAB/client/scripts/open_socket_revocation.py" "$@"; }
OUT="$LAB/data/raw"

restart_app false baseline
echo "DEEP_A1_C1_BASELINE_30x120"
run_e3 --config bearer --runs 30 --cap-seconds 120 --ws-mode-label baseline --out "$OUT/deep-e3-a-c1-baseline-120s.csv"
echo "DEEP_A1_C1_LONG_5x900"
run_e3 --config bearer --runs 5 --cap-seconds 900 --ws-mode-label baseline --out "$OUT/deep-e3-a-c1-long-900s.csv"

restart_app true baseline
echo "DEEP_A2_C2_BASELINE_30x120"
run_e3 --config dpop --runs 30 --cap-seconds 120 --ws-mode-label baseline --out "$OUT/deep-e3-a-c2-baseline-120s.csv"
echo "DEEP_A2_C2_LONG_5x900"
run_e3 --config dpop --runs 5 --cap-seconds 900 --ws-mode-label baseline --out "$OUT/deep-e3-a-c2-long-900s.csv"

restart_app false close-on-revoke
echo "DEEP_A3_C1_CLOSE_30x120"
run_e3 --config bearer --runs 30 --cap-seconds 120 --ws-mode-label close-on-revoke --out "$OUT/deep-e3-a-c1-closeonrevoke-120s.csv"
restart_app true close-on-revoke
echo "DEEP_A4_C2_CLOSE_30x120"
run_e3 --config dpop --runs 30 --cap-seconds 120 --ws-mode-label close-on-revoke --out "$OUT/deep-e3-a-c2-closeonrevoke-120s.csv"
restart_app false per-message-check
echo "DEEP_A5_C1_PERMESSAGE_30x120"
run_e3 --config bearer --runs 30 --cap-seconds 120 --ws-mode-label per-message-check --out "$OUT/deep-e3-a-c1-permessage-120s.csv"
restart_app false periodic-check 5
echo "DEEP_A6_C1_PERIODIC_10x120"
run_e3 --config bearer --runs 10 --cap-seconds 120 --ws-mode-label periodic-check --out "$OUT/deep-e3-a-c1-periodic-120s.csv"

echo "DEEP_RUN_COMPLETE"
