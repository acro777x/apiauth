"""E3 / TC-09,10,11 — OPEN-WebSocket revocation survival (PRIMARY experiment).
Actor (DECISIONS ⑧): the revoked user's OWN socket keeps sending after logout.
Fixed rate 2 msg/s => resolution ±0.5 s (DECISIONS ⑥). Cap 120 s, right-censored
reported as >=120s, never exact (DECISIONS ⑤). Token TTL must exceed cap (⑥/④).
Modes are SERVER-side (app.ws.mode): baseline | close-on-revoke | per-message-check.
Success per message = DELIVERED to recipient socket.
Usage: python scripts/open_socket_revocation.py --config bearer --runs 30 --cap-seconds 120 --out ../../data/raw/e3.csv
"""
import argparse
import datetime as dt
import json
import os
import queue
import sys
import threading
import time
import uuid
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
import requests  # noqa: E402
import websocket  # noqa: E402

from dpop_client import bearer_headers, dpop_headers, generate_key  # noqa: E402
from lab_common import TokenProvider, base_row, new_run_id, now_utc, write_rows  # noqa: E402

RATE_HZ = 2.0  # DECISIONS ⑥ — measurement resolution ±0.5s


def utc_from_iso(s: str) -> dt.datetime:
    return dt.datetime.fromisoformat(s.replace("Z", "+00:00"))


def drain(ws, q):
    try:
        while True:
            q.put((now_utc(), ws.recv()))
    except Exception:
        return


def connect(ws_url, config, token, key):
    hdrs = bearer_headers(token) if config == "bearer" else dpop_headers(key, token, "GET", ws_url)
    return websocket.create_connection(ws_url, header=[f"{k}: {v}" for k, v in hdrs.items()], timeout=10)


def one_run(args, provider, victim_key, recip_key, idx):
    run_id = new_run_id()
    http_base = args.base.rstrip("/")
    ws_url = http_base.replace("http://", "ws://").replace("https://", "wss://") + "/ws"
    victim_token = provider.get(os.environ.get("LAB_USER_VICTIM", "victim"), dpop_key=victim_key)
    recip_token = provider.get(os.environ.get("LAB_USER_RECIPIENT", "recipient"), dpop_key=recip_key)

    q: queue.Queue = queue.Queue()
    recipient = connect(ws_url, args.config, recip_token, recip_key)
    threading.Thread(target=drain, args=(recipient, q), daemon=True).start()
    sender = connect(ws_url, args.config, victim_token, victim_key)
    time.sleep(0.5)

    delivered_at: dict[str, str] = {}

    def collect(timeout=0.6):
        end = time.monotonic() + timeout
        while time.monotonic() < end:
            try:
                ts, msg = q.get(timeout=max(0.05, end - time.monotonic()))
                if '"delivered":true' in msg or '"delivered": true' in msg:
                    mid = json.loads(msg).get("message_id", "")
                    if mid:
                        delivered_at[mid] = ts
            except queue.Empty:
                break

    # Baseline: 10 messages BEFORE revocation; recipient must confirm delivery.
    baseline_ids = []
    for n in range(10):
        mid = f"e3-{run_id}-base-{n}-{uuid.uuid4().hex[:6]}"
        baseline_ids.append(mid)
        sender.send(json.dumps({"message_id": mid, "to": args.recipient_user, "body": "synthetic-e3"}))
        time.sleep(1.0 / RATE_HZ)
    collect(1.5)
    baseline_ok = sum(1 for m in baseline_ids if m in delivered_at)
    if baseline_ok < 10:
        recipient.close(); sender.close()
        raise RuntimeError(f"run {idx}: baseline delivery {baseline_ok}/10 — abort run (TC-02 must pass first)")

    # Trigger revocation; server-side timestamp is authoritative.
    logout_url = f"{http_base}/auth/logout"
    hdrs = (bearer_headers(victim_token) if args.config == "bearer"
            else dpop_headers(victim_key, victim_token, "POST", logout_url))
    resp = requests.post(logout_url, headers=hdrs, timeout=10)
    resp.raise_for_status()
    payload = resp.json()
    t_rev_server = payload["revocation_timestamp_utc"]
    t_rev = utc_from_iso(t_rev_server)
    revocation_event_id = payload.get("revoked_jti", run_id)

    # Keep sending at RATE_HZ until rejection/close or cap.
    post_ids: list[str] = []
    close_code, close_initiator, stop_reason = "", "", "cap"
    deadline = time.monotonic() + args.cap_seconds
    next_tick = time.monotonic()
    sock_error = None
    try:
        while time.monotonic() < deadline:
            mid = f"e3-{run_id}-post-{len(post_ids)}-{uuid.uuid4().hex[:6]}"
            post_ids.append((mid, now_utc()))
            sender.send(json.dumps({"message_id": mid, "to": args.recipient_user, "body": "synthetic-e3"}))
            if sender.sock and sender.sock.gettimeout() is not None:
                pass
            next_tick += 1.0 / RATE_HZ
            collect(0.55)
            # socket closed by server? (peek longer + connected flag: periodic-close smoke
            # showed the 50ms peek could miss the close frame and mislabel stop as "cap")
            if getattr(sender, "connected", True) is False:
                stop_reason = "socket-closed"
                close_initiator = "server"
                break
            try:
                sender.settimeout(0.3)
                peek = sender.recv()
                if "token_revoked" in peek:
                    stop_reason = "rejected-per-message"
                    break
            except websocket.WebSocketTimeoutException:
                pass
            except websocket.WebSocketConnectionClosedException as e:
                stop_reason = "socket-closed"
                close_code = str(getattr(e, "rcvd", "") or "")
                close_initiator = "server"
                sock_error = e
                break
            sender.settimeout(10)
            sleep_for = next_tick - time.monotonic()
            if sleep_for > 0:
                time.sleep(sleep_for)
    except websocket.WebSocketConnectionClosedException as e:
        stop_reason = "socket-closed"
        close_code = str(getattr(e, "rcvd", "") or "")
        close_initiator = "server"
    except Exception as e:  # send on closed socket etc.
        stop_reason = "socket-error"
        sock_error = e
    collect(1.0)

    delivered_post = [(mid, sent) for mid, sent in post_ids if mid in delivered_at]
    if delivered_post:
        last_mid, last_sent = delivered_post[-1]
        last_completed = utc_from_iso(delivered_at[last_mid])
        survival = (last_completed - t_rev).total_seconds()
    else:
        survival = 0.0
    censored = stop_reason == "cap" and bool(delivered_post)

    row = base_row("E3", run_id, "C1" if args.config == "bearer" else "C2",
                   "TC-09" if args.ws_mode_label == "baseline" else args.ws_mode_label)
    row.update({
        "trial_id": idx, "client_role": "revoked-owner", "synthetic_user_id": os.environ.get("LAB_USER_VICTIM", "victim"),
        "endpoint_or_ws_path": "/ws", "request_method": "GET", "token_type": args.config,
        "token_validity_state": "revoked-after-handshake",
        "dpop_enabled": str(args.config == "dpop").lower(),
        "dpop_proof_present": "true" if args.config == "dpop" else "false",
        "dpop_proof_valid": "true" if args.config == "dpop" else "false",
        "revocation_event_id": revocation_event_id, "revocation_timestamp_utc": t_rev_server,
        "ws_close_code": close_code, "error_category": stop_reason,
        "survival_seconds": round(max(survival, 0.0), 3),
        "censored": str(censored).lower(), "message_rate_hz": RATE_HZ,
        "post_revoke_delivered_count": len(delivered_post), "post_revoke_sent_count": len(post_ids),
        "protected_action_completed": str(bool(delivered_post)).lower(),
        "message_delivered_to_recipient": str(bool(delivered_post)).lower(),
        "notes": (f"baseline_delivered=10/10; post_revoke_delivered={len(delivered_post)}/{len(post_ids)}; "
                  f"stop={stop_reason}; close_initiator={close_initiator}; "
                  f"survival={' >=' if censored else ''}{round(max(survival,0.0),3)}s; mode={args.ws_mode_label}; "
                  f"sockets_closed_at_logout={payload.get('sockets_closed','?')}"),
    })
    try:
        sender.close()
    except Exception:
        pass
    recipient.close()
    return row


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://localhost:8080"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--runs", type=int, default=30)
    ap.add_argument("--cap-seconds", type=float, default=120.0)
    ap.add_argument("--out", required=True)
    ap.add_argument("--recipient-user", default=os.environ.get("LAB_USER_RECIPIENT", "recipient"))
    ap.add_argument("--ws-mode-label", default="baseline",
                    help="server app.ws.mode in effect: baseline|TC-11(close-on-revoke)|per-message-check")
    args = ap.parse_args()

    victim_key = generate_key() if args.config == "dpop" else None
    recip_key = generate_key() if args.config == "dpop" else None
    provider = TokenProvider(dpop_key=victim_key)
    rows = []
    for idx in range(1, args.runs + 1):
        row = one_run(args, provider, victim_key, recip_key, idx)
        rows.append(row)
        print(f"run {idx}/{args.runs}: survival={row['survival_seconds']}s censored={row['censored']} stop={row['error_category']}")
        write_rows(args.out, [row])  # flush per run: a crash never loses finished runs
    print(f"done {len(rows)} runs -> {args.out}")


if __name__ == "__main__":
    main()
