"""E2 / TC-04 — stolen-token replay on a NEW WebSocket handshake (Design A).
Handshake accepted != attack success: attacker must also get a message
DELIVERED to the recipient socket. Both are recorded separately.
Usage: python scripts/replay_websocket_handshake.py --config bearer|dpop --trials 100 --out ../../data/raw/e2.csv
"""
import argparse
import json
import os
import queue
import sys
import threading
import time
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import websocket  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import TokenProvider, base_row, new_run_id, now_utc, write_rows  # noqa: E402


def drain(ws, q):
    try:
        while True:
            q.put(ws.recv())
    except Exception:
        return


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--trials", type=int, default=100)
    ap.add_argument("--out", required=True)
    ap.add_argument("--variant", choices=["no-proof", "wrong-key"], default="no-proof")
    ap.add_argument("--recipient-user", default=os.environ.get("LAB_USER_RECIPIENT", "recipient"))
    args = ap.parse_args()

    ws_base = args.base.replace("http://", "ws://").replace("https://", "wss://").rstrip("/")
    ws_url = f"{ws_base}/ws"
    victim_key = generate_key() if args.config == "dpop" else None
    attacker_key = generate_key()
    provider = TokenProvider(dpop_key=victim_key)
    configuration = "C1" if args.config == "bearer" else "C2"
    run_id = new_run_id()
    rows = []

    # Legitimate recipient socket (its own identity + its own DPoP key in C2).
    recip_key = generate_key() if args.config == "dpop" else None
    recip_token = provider.get(os.environ.get("LAB_USER_RECIPIENT", "recipient"), dpop_key=recip_key)
    recip_headers = ([f"{k}: {v}" for k, v in bearer_headers(recip_token).items()] if args.config == "bearer"
                     else [f"{k}: {v}" for k, v in dpop_headers(recip_key, recip_token, "GET", ws_url).items()])
    recipient = websocket.create_connection(ws_url, header=recip_headers, timeout=10)
    q: queue.Queue = queue.Queue()
    threading.Thread(target=drain, args=(recipient, q), daemon=True).start()
    time.sleep(0.5)

    for i in range(1, args.trials + 1):
        stolen = provider.get()
        if args.config == "bearer":
            headers = [f"Authorization: Bearer {stolen}"]
            proof_present, proof_valid = "false", "false"
        elif args.variant == "no-proof":
            headers = [f"Authorization: DPoP {stolen}"]
            proof_present, proof_valid = "false", "false"
        else:
            headers = [f"{k}: {v}" for k, v in dpop_headers(attacker_key, stolen, "GET", ws_url).items()]
            proof_present, proof_valid = "true", "false"
        mid = f"e2-{uuid.uuid4().hex[:12]}"
        handshake, delivered, close_code = "rejected", "false", ""
        sent_at = now_utc()
        start = time.monotonic()
        try:
            attacker = websocket.create_connection(ws_url, header=headers, timeout=10)
            handshake = "accepted"
            attacker.send(json.dumps({"message_id": mid, "to": args.recipient_user, "body": "synthetic-e2"}))
            deadline = time.monotonic() + 2.0
            while time.monotonic() < deadline:
                try:
                    msg = q.get(timeout=max(0.1, deadline - time.monotonic()))
                    if mid in msg:
                        delivered = "true"
                        break
                except queue.Empty:
                    break
            try:
                attacker.close()
            except Exception:
                pass
        except websocket.WebSocketException as e:
            close_code = str(getattr(e, "rcvd", "") or "")[:50]
        latency_ms = round((time.monotonic() - start) * 1000, 1)

        row = base_row("E2", run_id, configuration, "TC-04")
        row.update({
            "trial_id": i, "timestamp_utc": now_utc(), "client_role": "attacker",
            "synthetic_user_id": "victim-stolen-token", "endpoint_or_ws_path": "/ws",
            "request_method": "GET", "token_type": args.config,
            "token_validity_state": "valid-unrevoked",
            "dpop_enabled": str(args.config == "dpop").lower(),
            "dpop_proof_present": proof_present, "dpop_proof_valid": proof_valid,
            "request_sent_timestamp_utc": sent_at,
            "authorization_decision": "allow" if delivered == "true" else "deny",
            "ws_handshake_result": handshake, "ws_close_code": close_code,
            "protected_action_completed": delivered,
            "message_id": mid, "message_delivered_to_recipient": delivered,
            "latency_ms": latency_ms,
            "notes": f"design=A non-browser headers; token_source={provider.mode}; variant={args.variant}",
        })
        rows.append(row)
        if i % 10 == 0:
            print(f"trial {i}/{args.trials}: protected successes = {sum(r['protected_action_completed']=='true' for r in rows)}")
    recipient.close()
    write_rows(args.out, rows)


if __name__ == "__main__":
    main()
