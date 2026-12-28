"""E3 (System D, adopted buildswitharpit STOMP) — replication of open-socket survival.
Upstream auth: its own HS256 JWT (register/login REST). Lab patch adds access-token
jti denylist checked at CONNECT and (mitigated modes) per room frame; revocation
trigger = POST /lab/logout with the victim access token (server ts authoritative).
DPoP arm is NOT run on System D (documented limitation; D replicates the revocation
gap on a Bearer-token stack). 2 msg/s, --cap-seconds 10 smoke / 120 study.
Usage: python scripts/realtime_open_socket_revocation.py --runs 1 --cap-seconds 10 --out ../../data/raw/smoke-realtime-e3.csv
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

from lab_common import base_row, new_run_id, now_utc, write_rows  # noqa: E402

RATE_HZ = 2.0
PW = "SecurePass123!"
_USER_IDS: dict[str, int] = {}  # Step 50 fix: register once per server lifetime, cache uid


def account(base, email, username):
    s = requests.Session()
    uid = _USER_IDS.get(email)
    if uid is None:
        r = s.post(base + "/api/auth/register", json={"email": email, "password": PW, "username": username}, timeout=10)
        try:
            uid = r.json().get("id")
        except Exception:
            uid = None
        if uid is None:
            raise RuntimeError(f"register failed for {email}: {r.status_code} {r.text[:150]}")
        _USER_IDS[email] = uid
    r = s.post(base + "/api/auth/login", json={"email": email, "password": PW}, timeout=10)
    r.raise_for_status()
    token = r.json()["accessToken"]
    return s, token, uid


def drain(ws, q):
    try:
        while True:
            q.put((now_utc(), ws.recv()))
    except Exception:
        return


def utc_from_iso(s):
    return dt.datetime.fromisoformat(s.replace("Z", "+00:00"))


def connect_stomp(ws_url, token, room_id):
    ws = websocket.create_connection(ws_url, timeout=10)
    ws.send(f"CONNECT\naccept-version:1.2\nhost:localhost\nAuthorization:Bearer {token}\n\n\x00")
    frame = ws.recv()
    if not frame.startswith("CONNECTED"):
        raise RuntimeError(f"CONNECT refused: {frame[:160]!r}")
    ws.send(f"SUBSCRIBE\nid:0\ndestination:/topic/rooms/{room_id}\n\n\x00")
    return ws


def one_run(args, idx):
    run_id = new_run_id()
    base = args.base.rstrip("/")
    ws_url = base.replace("http://", "ws://").replace("https://", "wss://") + "/ws/websocket"
    _sa, alice_tok, alice_id = account(base, "alice-lab@example.com", "alice-lab")
    _sb, bob_tok, bob_id = account(base, "bob-lab@example.com", "bob-lab")
    if bob_id is None:
        raise RuntimeError("bob register/login did not return id (duplicate on rerun? restart server for fresh H2)")
    r = requests.post(f"{base}/api/rooms/direct/{bob_id}",
                      headers={"Authorization": f"Bearer {alice_tok}"}, timeout=10)
    r.raise_for_status()
    room_id = r.json()["id"]

    rq: queue.Queue = queue.Queue()
    sq: queue.Queue = queue.Queue()
    recipient = connect_stomp(ws_url, bob_tok, room_id)
    threading.Thread(target=drain, args=(recipient, rq), daemon=True).start()
    sender = connect_stomp(ws_url, alice_tok, room_id)
    threading.Thread(target=drain, args=(sender, sq), daemon=True).start()
    time.sleep(0.5)

    delivered_at: dict[str, str] = {}
    watch: set[str] = set()

    def collect(timeout=0.6):
        errs = []
        end = time.monotonic() + timeout
        while time.monotonic() < end:
            try:
                ts, frame = rq.get(timeout=max(0.05, end - time.monotonic()))
                for mid in list(watch):
                    if mid in frame:
                        delivered_at[mid] = ts
            except queue.Empty:
                break
        while True:
            try:
                _ts, frame = sq.get_nowait()
                if "ERROR" in frame:
                    errs.append(frame[:200])
            except queue.Empty:
                break
        return errs

    def send(mid):
        body = json.dumps({"content": mid})
        sender.send(f"SEND\ndestination:/app/rooms/{room_id}/send\ncontent-type:application/json\ncontent-length:{len(body)}\n\n{body}\x00")

    for n in range(10):
        mid = f"rt-{run_id}-base-{n}-{uuid.uuid4().hex[:6]}"
        watch.add(mid)
        send(mid)
        time.sleep(1.0 / RATE_HZ)
    collect(1.5)
    if len(delivered_at) < 10:
        raise RuntimeError(f"run {idx}: baseline {len(delivered_at)}/10 - abort")

    resp = requests.post(f"{base}/lab/logout", headers={"Authorization": f"Bearer {alice_tok}"}, timeout=10)
    resp.raise_for_status()
    payload = resp.json()
    t_rev_s = payload["revocation_timestamp_utc"]
    t_rev = utc_from_iso(t_rev_s)

    post_ids = []
    stop_reason = "cap"
    deadline = time.monotonic() + args.cap_seconds
    next_tick = time.monotonic()
    while time.monotonic() < deadline:
        mid = f"rt-{run_id}-post-{len(post_ids)}-{uuid.uuid4().hex[:6]}"
        watch.add(mid)
        post_ids.append(mid)
        try:
            send(mid)
        except Exception:
            stop_reason = "socket-error"
            break
        if collect(0.55):
            stop_reason = "rejected-per-message"
            break
        next_tick += 1.0 / RATE_HZ
        sleep_for = next_tick - time.monotonic()
        if sleep_for > 0:
            time.sleep(sleep_for)
    collect(1.0)

    delivered_post = [m for m in post_ids if m in delivered_at]
    survival = (utc_from_iso(delivered_at[delivered_post[-1]]) - t_rev).total_seconds() if delivered_post else 0.0
    censored = stop_reason == "cap" and bool(delivered_post)
    row = base_row("E3-REALTIME", run_id, "C1", "TC-09" if args.ws_mode_label == "baseline" else "TC-11")
    row.update({
        "trial_id": idx, "client_role": "revoked-owner", "synthetic_user_id": "alice-lab",
        "endpoint_or_ws_path": "/ws (STOMP rooms)", "request_method": "GET", "token_type": "bearer-hs256-upstream",
        "token_validity_state": "revoked-after-connect", "dpop_enabled": "false",
        "revocation_event_id": payload.get("revoked_jti", run_id), "revocation_timestamp_utc": t_rev_s,
        "error_category": stop_reason, "survival_seconds": round(max(survival, 0.0), 3),
        "censored": str(censored).lower(), "message_rate_hz": RATE_HZ,
        "post_revoke_delivered_count": len(delivered_post), "post_revoke_sent_count": len(post_ids),
        "protected_action_completed": str(bool(delivered_post)).lower(),
        "message_delivered_to_recipient": str(bool(delivered_post)).lower(),
        "notes": (f"adopted=buildswitharpit@41cac1a; baseline=10/10; post={len(delivered_post)}/{len(post_ids)}; "
                  f"mode={args.ws_mode_label}; DPoP arm not run on System D"),
    })
    for ws in (sender, recipient):
        try:
            ws.close()
        except Exception:
            pass
    return row


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default=os.environ.get("LAB_BASE", "http://127.0.0.1:18087"))
    ap.add_argument("--runs", type=int, default=1)
    ap.add_argument("--cap-seconds", type=float, default=120.0)
    ap.add_argument("--out", required=True)
    ap.add_argument("--ws-mode-label", default="baseline")
    ap.add_argument("--start-index", type=int, default=1,
                    help="first trial_id when resuming an existing CSV without overwriting rows")
    args = ap.parse_args()
    for idx in range(args.start_index, args.start_index + args.runs):
        row = one_run(args, idx)
        print(f"run {idx}: survival={row['survival_seconds']}s censored={row['censored']} stop={row['error_category']}")
        write_rows(args.out, [row])


if __name__ == "__main__":
    main()
