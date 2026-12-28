#!/usr/bin/env bash
# Study-scale replication runner for Systems B (callicoder STOMP), C (gaofangyu raw WS),
# D (buildswitharpit STOMP). Run ONLY after System A core + C baseline are done;
# uses lab_issuer (sub=username) for B/C/D to match their 13 Dec smoke configuration.
# Usage: ./scripts/study_replicate_bcd.sh B | D   (C handled separately in Step 48)
set -euo pipefail
LAB="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SYS="${1:?usage: study_replicate_bcd.sh B|D}"
J17="$HOME/.local/jdk17/bin/java"
J21="/usr/lib/jvm/java-21-openjdk-amd64/bin/java"

export LAB_TOKEN_URL="http://127.0.0.1:18081/realms/lab/protocol/openid-connect/token"
export LAB_CLIENT_ID="lab" LAB_PASSWORD="lab"
export LAB_USERNAME="victim" LAB_USER_VICTIM="victim" LAB_USER_RECIPIENT="recipient"

python3 "$LAB/tools/lab_issuer.py" --port 18081 >/tmp/opencode/issuer-repl.out 2>&1 &
ISS=$!; sleep 3
cleanup() { kill "$ISS" "${APP:-}" 2>/dev/null || true; }
trap cleanup EXIT

case "$SYS" in
  B)
    export JWT_ISSUER="http://127.0.0.1:18081/realms/lab"
    export JWT_JWK_SET_URI="http://127.0.0.1:18081/realms/lab/protocol/openid-connect/certs"
    export JWT_AUDIENCE="api-auth"
    U="$LAB/adopted/upstream"
    WS_MODE=baseline DPOP_ENABLED=false JAVA_HOME="$HOME/.local/jdk17" \
      "$J17" -jar "$U/target/websocket-demo-0.0.1-SNAPSHOT.jar" --server.port=8082 >/tmp/opencode/sysb-base.out 2>&1 &
    APP=$!; sleep 12
    export LAB_BASE="http://127.0.0.1:8082"
    python3 "$LAB/client/scripts/stomp_open_socket_revocation.py" --config bearer --runs 10 --cap-seconds 30 --ws-mode-label baseline --out "$LAB/data/raw/study-e3-b-c1-baseline-30s.csv"
    kill "$APP" 2>/dev/null; sleep 3
    WS_MODE=per-message-check DPOP_ENABLED=false JAVA_HOME="$HOME/.local/jdk17" \
      "$J17" -jar "$U/target/websocket-demo-0.0.1-SNAPSHOT.jar" --server.port=8082 >/tmp/opencode/sysb-pmc.out 2>&1 &
    APP=$!; sleep 12
    python3 "$LAB/client/scripts/stomp_open_socket_revocation.py" --config bearer --runs 10 --cap-seconds 30 --ws-mode-label per-message-check --out "$LAB/data/raw/study-e3-b-c1-permessage-30s.csv"
    ;;
  D)
    WS_MODE=baseline "$J21" -jar "$LAB/adopted/system-d/app/target/realtime-chat-app.jar" --server.port=18087 >/tmp/opencode/sysd-base.out 2>&1 &
    APP=$!; sleep 12
    export LAB_BASE="http://127.0.0.1:18087"
    python3 "$LAB/client/scripts/realtime_open_socket_revocation.py" --runs 10 --cap-seconds 30 --ws-mode-label baseline --out "$LAB/data/raw/study-e3-d-c1-baseline-30s.csv"
    kill "$APP" 2>/dev/null; sleep 3
    WS_MODE=per-message-check "$J21" -jar "$LAB/adopted/system-d/app/target/realtime-chat-app.jar" --server.port=18087 >/tmp/opencode/sysd-pmc.out 2>&1 &
    APP=$!; sleep 12
    python3 "$LAB/client/scripts/realtime_open_socket_revocation.py" --runs 10 --cap-seconds 30 --ws-mode-label per-message-check --out "$LAB/data/raw/study-e3-d-c1-permessage-30s.csv"
    ;;
esac
echo "${SYS}_REPLICATION_DONE"
