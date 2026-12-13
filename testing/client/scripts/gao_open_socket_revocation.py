"""E3 (System C, adopted gaofangyu raw-WS) — open-socket revocation survival.
Upstream flow: register/login (HttpSession) -> POST /session creates duo session
(returned sessionId is buggy 0 upstream; actual id read from GET /sessionList).
Experiment WS connections use JWT (+DPoP proof in C2) handshake headers; the lab
interceptor binds the DB user by token subject (== upstream username).
Modes (server WS_MODE): baseline | per-message-check | close-on-revoke.
2 msg/s (±0.5s), --cap-seconds default 120 (study), 10 for smoke.
Usage: python scripts/gao_open_socket_revocation.py --config bearer --runs 1 --cap-seconds 10 --out ../../data/raw/smoke-gao-e3.csv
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
VICTIM = os.environ.get("LAB_USER_VICTIM", "victim")
RECIPIENT = os.environ.get("LAB_USER_RECIPIENT", "recipient")


def ensure_user(base, name):
    s = requests.Session()
    s.post(base + "/register", data={"username": name, "password": "pw123456"}, timeout=10)
    r = s.post(base + "/login", data={"username": name, "password": "pw123456"}, timeout=10)
    u = r.json()
    if not u.get("userId"):
        raise RuntimeError(f"login failed for {name}: {r.text[:120]}")
    return s, u["userId"]


def duo_session_id(base, alice_sess, bob_id):
    # Upstream quirk (verified live): addMessageSession never reads back the generated
    # key, so linking rows are inserted with sessionId=0 and the API returns {"sessionId":0}.
    # Upstream's own client uses that 0; friends lookup by sessionId=0 then finds the pair.
    r = alice_sess.post(base + "/session", params={"toUserId": bob_id}, timeout=10)
    return r.json()["sessionId"]


def drain(ws, q):
    try:
        while True:
            q.put((now_utc(), ws.recv()))
    except Exception:
        return


def utc_from_iso(s):
    return dt.datetime.fromisoformat(s.replace("Z", "+00:00"))


def connect(ws_url, config, token, key):
    hdrs = bearer_headers(token) if config == "bearer" else dpop_headers(key, token, "GET", ws_url)
    return websocket.create_connection(ws_url, header=[f"{k}: {v}" for k, v in hdrs.items()], timeout=10)


def one_run(args, provider, victim_key, recip_key, idx):
    run_id = new_run_id()
    base = args.base.rstrip("/")
    ws_url = base.replace("http://", "ws://").replace("https://", "wss://") + "/WebSocketMessage"
    alice_sess, alice_id = ensure_user(base, VICTIM)
    _sb, bob_id = ensure_user(base, RECIPIENT)
    sid = duo_session_id(base, alice_sess, bob_id)

    victim_token = provider.get(VICTIM, dpop_key=victim_key)
    recip_token = provider.get(RECIPIENT, dpop_key=recip_key)
    rq: queue.Queue = queue.Queue()
    recipient = connect(ws_url, args.config, recip_token, recip_key)
    threading.Thread(target=drain, args=(recipient, rq), daemon=True).start()
    sender = connect(ws_url, args.config, victim_token, victim_key)
    time.sleep(0.5)

    delivered_at: dict[str, str] = {}
    watch: set[str] = set()

    def collect(timeout=0.6):
        end = time.monotonic() + timeout
        while time.monotonic() < end:
            try:
                ts, frame = rq.get(timeout=max(0.05, end - time.monotonic()))
                for mid in list(watch):
                    if mid in frame:
                        delivered_at[mid] = ts
            except queue.Empty:
                break

    def send(mid):
        sender.send(json.dumps({"type": "message", "sessionId": sid, "content": mid}))

    for n in range(10):
        mid = f"gao-{run_id}-base-{n}-{uuid.uuid4().hex[:6]}"
        watch.add(mid)
        send(mid)
        time.sleep(1.0 / RATE_HZ)
    collect(1.5)
    if len(delivered_at) < 10:
        raise RuntimeError(f"run {idx}: baseline {len(delivered_at)}/10 - abort (check JWT handshake/DB user)")

    logout_url = f"{base}/auth/logout"
    hdrs = (bearer_headers(victim_token) if args.config == "bearer"
            else dpop_headers(victim_key, victim_token, "POST", logout_url))
    resp = requests.post(logout_url, headers=hdrs, timeout=10)
    resp.raise_for_status()
    payload = resp.json()
    t_rev_s = payload["revocation_timestamp_utc"]
    t_rev = utc_from_iso(t_rev_s)

    post_ids = []
    stop_reason = "cap"
    deadline = time.monotonic() + args.cap_seconds
    next_tick = time.monotonic()
    while time.monotonic() < deadline:
        mid = f"gao-{run_id}-post-{len(post_ids)}-{uuid.uuid4().hex[:6]}"
        watch.add(mid)
        post_ids.append(mid)
        try:
            send(mid)
        except Exception:
            stop_reason = "socket-closed"
            break
        collect(0.55)
        # Sender socket closed by server? probe non-blocking-ish via short timeout recv on a dup? Use connected check:
        if getattr(sender, "connected", True) is False:
            stop_reason = "socket-closed"
            break
        next_tick += 1.0 / RATE_HZ
        sleep_for = next_tick - time.monotonic()
        if sleep_for > 0:
            time.sleep(sleep_for)
    collect(1.0)

    delivered_post = [m for m in post_ids if m in delivered_at]
    survival = (utc_from_iso(delivered_at[delivered_post[-1]]) - t_rev).total_seconds() if delivered_post else 0.0
    censored = stop_reason == "cap" and bool(delivered_post)
    if stop_reason == "cap" and not delivered_post:
        stop_reason = "no-post-delivery (closed/rejected)"
    row = base_row("E3-GAO", run_id, "C1" if args.config == "bearer" else "C2",
                   "TC-09" if args.ws_mode_label == "baseline" else "TC-11")
    row.update({
        "trial_id": idx, "client_role": "revoked-owner", "synthetic_user_id": VICTIM,
        "endpoint_or_ws_path": "/WebSocketMessage (raw)", "request_method": "GET",
        "token_type": args.config, "token_validity_state": "revoked-after-handshake",
        "dpop_enabled": str(args.config == "dpop").lower(),
        "revocation_event_id": payload.get("revoked_jti", run_id), "revocation_timestamp_utc": t_rev_s,
        "error_category": stop_reason, "survival_seconds": round(max(survival, 0.0), 3),
        "censored": str(censored).lower(), "message_rate_hz": RATE_HZ,
        "post_revoke_delivered_count": len(delivered_post), "post_revoke_sent_count": len(post_ids),
        "protected_action_completed": str(bool(delivered_post)).lower(),
        "message_delivered_to_recipient": str(bool(delivered_post)).lower(),
        "notes": (f"adopted=gaofangyu@157c19e; baseline=10/10; post={len(delivered_post)}/{len(post_ids)}; "
                  f"mode={args.ws_mode_label}; sockets_closed_at_logout={payload.get('sockets_closed','?')}"),
    })
    for ws in (sender, recipient):
        try:
            ws.close()
        except Exception:
            pass
    return row


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://127.0.0.1:18086"))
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
        print(f"run {idx}: survival={row['survival_seconds']}s censored={row['censored']} stop={row['error_category']}")
        write_rows(args.out, [row])


if __name__ == "__main__":
    main()
