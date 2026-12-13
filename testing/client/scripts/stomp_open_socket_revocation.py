"""E3 (STOMP adopted system) — open-socket revocation survival over STOMP.
System B = adopted public callicoder demo + our patch (testing/adopted/).
Same semantics as the raw-WS E3: 2 msg/s (±0.5s), cap (default 120s in study,
use --cap-seconds 10 for smoke), survival = last DELIVERED-to-recipient - server
revocation time, censored reported as >=cap. Server mode is operator-set:
baseline (no per-message recheck) | per-message-check | close-on-revoke
(on STOMP, close-on-revoke = reject at next SEND; see StompAuthInterceptor).
Usage: python scripts/stomp_open_socket_revocation.py --config bearer --runs 1 --cap-seconds 10 --out ../../data/raw/smoke-stomp-e3.csv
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

RATE_HZ = 2.0


def connect_stomp(ws_url, config, token, key):
    hdrs = bearer_headers(token) if config == "bearer" else dpop_headers(key, token, "GET", ws_url)
    ws = websocket.create_connection(ws_url, header=[f"{k}: {v}" for k, v in hdrs.items()], timeout=10)
    scheme = "Bearer" if config == "bearer" else "DPoP"
    ws.send(f"CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:{scheme} {token}\n\n\x00")
    frame = ws.recv()
    if not frame.startswith("CONNECTED"):
        raise RuntimeError(f"STOMP CONNECT refused: {frame[:120]!r}")
    ws.send("SUBSCRIBE\nid:0\ndestination:/topic/public\n\n\x00")
    return ws


def drain(ws, q):
    try:
        while True:
            q.put((now_utc(), ws.recv()))
    except Exception:
        return


def utc_from_iso(s: str) -> dt.datetime:
    return dt.datetime.fromisoformat(s.replace("Z", "+00:00"))


def one_run(args, provider, victim_key, recip_key, idx):
    run_id = new_run_id()
    http_base = args.base.rstrip("/")
    ws_url = http_base.replace("http://", "ws://").replace("https://", "wss://") + "/ws-raw"
    victim_token = provider.get(os.environ.get("LAB_USER_VICTIM", "victim"), dpop_key=victim_key)
    recip_token = provider.get(os.environ.get("LAB_USER_RECIPIENT", "recipient"), dpop_key=recip_key)

    rq: queue.Queue = queue.Queue()
    sq: queue.Queue = queue.Queue()
    recipient = connect_stomp(ws_url, args.config, recip_token, recip_key)
    threading.Thread(target=drain, args=(recipient, rq), daemon=True).start()
    sender = connect_stomp(ws_url, args.config, victim_token, victim_key)
    threading.Thread(target=drain, args=(sender, sq), daemon=True).start()
    time.sleep(0.5)

    delivered_at: dict[str, str] = {}
    sender_rewritten_ok = False

    def collect(timeout=0.6):
        nonlocal sender_rewritten_ok
        end = time.monotonic() + timeout
        errors = []
        while time.monotonic() < end:
            try:
                ts, frame = rq.get(timeout=max(0.05, end - time.monotonic()))
                for mid, at in list(getattr(collect, "watch", {}).items()):
                    if mid in frame:
                        delivered_at[mid] = ts
                        if '"sender":"victim"' in frame.replace(" ", ""):
                            sender_rewritten_ok = True
            except queue.Empty:
                break
        while True:
            try:
                ts, frame = sq.get_nowait()
                if "ERROR" in frame:
                    errors.append(frame[:200])
            except queue.Empty:
                break
        return errors

    def send_msg(mid):
        body = json.dumps({"sender": "CLIENT-CLAIMED", "type": "CHAT", "content": mid})
        sender.send(f"SEND\ndestination:/app/chat.sendMessage\ncontent-type:application/json\ncontent-length:{len(body)}\n\n{body}\x00")

    # Baseline 10 (recipient must receive; also verifies sender rewritten to authenticated user)
    collect.watch = {}
    for n in range(10):
        mid = f"stomp-{run_id}-base-{n}-{uuid.uuid4().hex[:6]}"
        collect.watch[mid] = None
        send_msg(mid)
        time.sleep(1.0 / RATE_HZ)
    collect(1.5)
    if len(delivered_at) < 10:
        raise RuntimeError(f"run {idx}: baseline delivery {len(delivered_at)}/10 — abort (check STOMP patch/auth)")

    # Revoke (logout); server timestamp authoritative.
    logout_url = f"{http_base}/auth/logout"
    hdrs = (bearer_headers(victim_token) if args.config == "bearer"
            else dpop_headers(victim_key, victim_token, "POST", logout_url))
    resp = requests.post(logout_url, headers=hdrs, timeout=10)
    resp.raise_for_status()
    payload = resp.json()
    t_rev_s = payload["revocation_timestamp_utc"]
    t_rev = utc_from_iso(t_rev_s)

    post_ids = []
    stop_reason, server_errors = "cap", []
    deadline = time.monotonic() + args.cap_seconds
    next_tick = time.monotonic()
    while time.monotonic() < deadline:
        mid = f"stomp-{run_id}-post-{len(post_ids)}-{uuid.uuid4().hex[:6]}"
        collect.watch[mid] = None
        post_ids.append(mid)
        try:
            send_msg(mid)
        except Exception:
            stop_reason = "socket-error"
            break
        errs = collect(0.55)
        if errs:
            server_errors.extend(errs)
            stop_reason = "rejected-per-message"
            break
        next_tick += 1.0 / RATE_HZ
        sleep_for = next_tick - time.monotonic()
        if sleep_for > 0:
            time.sleep(sleep_for)
    collect(1.0)

    delivered_post = [m for m in post_ids if m in delivered_at]
    if delivered_post:
        survival = (utc_from_iso(delivered_at[delivered_post[-1]]) - t_rev).total_seconds()
    else:
        survival = 0.0
    censored = stop_reason == "cap" and bool(delivered_post)

    row = base_row("E3-STOMP", run_id, "C1" if args.config == "bearer" else "C2",
                   "TC-09" if args.ws_mode_label == "baseline" else "TC-11")
    row.update({
        "trial_id": idx, "client_role": "revoked-owner",
        "synthetic_user_id": os.environ.get("LAB_USER_VICTIM", "victim"),
        "endpoint_or_ws_path": "/ws-raw (STOMP)", "request_method": "GET", "token_type": args.config,
        "token_validity_state": "revoked-after-connect",
        "dpop_enabled": str(args.config == "dpop").lower(),
        "revocation_event_id": payload.get("revoked_jti", run_id), "revocation_timestamp_utc": t_rev_s,
        "error_category": stop_reason, "survival_seconds": round(max(survival, 0.0), 3),
        "censored": str(censored).lower(), "message_rate_hz": RATE_HZ,
        "post_revoke_delivered_count": len(delivered_post), "post_revoke_sent_count": len(post_ids),
        "protected_action_completed": str(bool(delivered_post)).lower(),
        "message_delivered_to_recipient": str(bool(delivered_post)).lower(),
        "notes": (f"adopted=callicoder@2b708dd; baseline=10/10; post_delivered={len(delivered_post)}/{len(post_ids)}; "
                  f"sender_rewritten={sender_rewritten_ok}; mode={args.ws_mode_label}; stop={stop_reason}"),
    })
    for ws in (sender, recipient):
        try:
            ws.close()
        except Exception:
            pass
    return row


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://127.0.0.1:8082"))
    ap.add_argument("--config", choices=["bearer", "dpop"], required=True)
    ap.add_argument("--runs", type=int, default=1)
    ap.add_argument("--cap-seconds", type=float, default=120.0)
    ap.add_argument("--out", required=True)
    ap.add_argument("--ws-mode-label", default="baseline")
    args = ap.parse_args()
    victim_key = generate_key() if args.config == "dpop" else None
    recip_key = generate_key() if args.config == "dpop" else None
    provider = TokenProvider(dpop_key=victim_key)
    for idx in range(1, args.runs + 1):
        row = one_run(args, provider, victim_key, recip_key, idx)
        print(f"run {idx}: survival={row['survival_seconds']}s censored={row['censored']} stop={row['error_category']} notes | {row['notes']}")
        write_rows(args.out, [row])


if __name__ == "__main__":
    main()
