#!/usr/bin/env bash
# System A study runner (Linux, Step 41 env-guard fix). Usage: ./scripts/study_run_a.sh A2|A3A6
# Guarantees DPOP_ENABLED / WS_MODE are ACTUALLY set inside the running app container
# before any trial (Step 41 caught a stale DPOP_ENABLED=false container producing
# 150 contaminated "C2" rows). Never run two batches concurrently.
set -euo pipefail
LAB="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BATCH="${1:?usage: study_run_a.sh A2|A3A6}"
export LAB_TOKEN_URL="http://127.0.0.1:8081/realms/lab/protocol/openid-connect/token"
export LAB_CLIENT_ID="api-auth" LAB_CLIENT_SECRET="lab-secret"
export LAB_USERNAME="victim" LAB_PASSWORD="labpass123"
export LAB_USER_VICTIM="victim" LAB_USER_RECIPIENT="recipient"
export LAB_BASE="http://127.0.0.1:8080"

restart_app() { # $1=DPOP_ENABLED $2=WS_MODE $3=PERIODIC_SECONDS
  cd "$LAB"
  DPOP_ENABLED="$1" WS_MODE="$2" WS_PERIODIC_SECONDS="${3:-5}" \
    docker compose up -d --force-recreate app >/dev/null 2>&1
  for i in $(seq 1 40); do
    curl -s -m 3 http://127.0.0.1:8080/actuator/health | grep -q UP && break
    sleep 5
  done
  # HARD GATE: verify actual container env matches requested config
  local got
  got="$(docker exec apiauth-app-1 env | grep -E '^DPOP_ENABLED=|^WS_MODE=' | tr '\n' ' ')"
  if [[ "$got" != *"DPOP_ENABLED=$1"* || "$got" != *"WS_MODE=$2"* ]]; then
    echo "FATAL env mismatch: requested DPOP_ENABLED=$1 WS_MODE=$2, got: $got" >&2
    exit 1
  fi
  echo "VERIFIED_APP_ENV: $got"
}

case "$BATCH" in
  A2)
    restart_app true baseline
    python3 "$LAB/client/scripts/valid_controls.py" --config dpop --base "$LAB_BASE" || exit 1
    python3 "$LAB/client/scripts/replay_http.py" --config dpop --variant no-proof --trials 100 --out "$LAB/data/raw/study-e1-c2.csv"
    python3 "$LAB/client/scripts/replay_http.py" --config dpop --variant wrong-key --trials 50 --out "$LAB/data/raw/study-e1-c2-wrongkey.csv"
    python3 "$LAB/client/scripts/replay_websocket_handshake.py" --config dpop --variant no-proof --trials 100 --out "$LAB/data/raw/study-e2-c2.csv"
    python3 "$LAB/client/scripts/http_revocation_poll.py" --config dpop --runs 30 --out "$LAB/data/raw/study-e4-c2.csv"
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config dpop --runs 20 --cap-seconds 30 --ws-mode-label baseline --out "$LAB/data/raw/study-e3-a-c2-baseline-30s.csv"
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config dpop --runs 5 --cap-seconds 120 --ws-mode-label baseline --out "$LAB/data/raw/study-e3-a-c2-baseline-120s.csv"
    ;;
  A3A6)
    restart_app false close-on-revoke
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config bearer --runs 20 --cap-seconds 30 --ws-mode-label close-on-revoke --out "$LAB/data/raw/study-e3-a-c1-closeonrevoke-30s.csv"
    restart_app true close-on-revoke
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config dpop --runs 20 --cap-seconds 30 --ws-mode-label close-on-revoke --out "$LAB/data/raw/study-e3-a-c2-closeonrevoke-30s.csv"
    restart_app false per-message-check
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config bearer --runs 20 --cap-seconds 30 --ws-mode-label per-message-check --out "$LAB/data/raw/study-e3-a-c1-permessage-30s.csv"
    restart_app false periodic-check 5
    python3 "$LAB/client/scripts/open_socket_revocation.py" --config bearer --runs 10 --cap-seconds 30 --ws-mode-label periodic-check --out "$LAB/data/raw/study-e3-a-c1-periodic-30s.csv"
    ;;
  *) echo "usage: study_run_a.sh A2|A3A6" >&2; exit 2 ;;
esac
echo "${BATCH}_DONE"
