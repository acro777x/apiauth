"""Shared helpers for experiment scripts. Synthetic lab users only.

Token acquisition (VERIFY.md #1 decides the real issuer):
  Option 1 (preferred): LAB_TOKEN_URL + LAB_CLIENT_ID/-SECRET + LAB_USERNAME/-PASSWORD
                        (+ LAB_KEYCLOAK_GRANT=password lab-only grant). DPoP key, if
                        given, is sent as a token-request proof (no ath, RFC 9449).
  Option 2 (operator-obtained): LAB_ACCESS_TOKEN env var (single token, reused).
                        Trials then share one token — recorded in CSV notes.
Tokens/keys are read from env/in-process only. Never written to CSV/logs.
"""
from __future__ import annotations

import csv
import datetime as dt
import os
import uuid

import requests

from dpop_client import dpop_proof

STUDY_ID = "zombie-token-2026"
SCHEMA = [
    "study_id", "experiment_id", "run_id", "trial_id", "configuration",
    "test_case_id", "timestamp_utc", "client_role", "synthetic_user_id",
    "endpoint_or_ws_path", "request_method", "token_type", "token_validity_state",
    "dpop_enabled", "dpop_proof_present", "dpop_proof_valid", "jti_cache_enabled",
    "revocation_event_id", "revocation_timestamp_utc", "request_sent_timestamp_utc",
    "server_received_timestamp_utc", "authorization_decision", "http_status",
    "ws_handshake_result", "ws_close_code", "protected_action_completed",
    "message_id", "message_delivered_to_recipient", "latency_ms",
    "error_category", "notes", "censored", "survival_seconds", "message_rate_hz",
    # Headline E3 metric upgrade (13 Dec): exact post-revocation delivered-message COUNT
    # within the fixed observation window — uncensored even when survival time is censored.
    "post_revoke_delivered_count", "post_revoke_sent_count",
]


def now_utc() -> str:
    return dt.datetime.now(dt.timezone.utc).isoformat()


def new_run_id() -> str:
    return uuid.uuid4().hex[:12]


def base_row(experiment_id: str, run_id: str, configuration: str, test_case_id: str) -> dict:
    row = {k: "" for k in SCHEMA}
    row.update({
        "study_id": STUDY_ID, "experiment_id": experiment_id, "run_id": run_id,
        "trial_id": "", "configuration": configuration, "test_case_id": test_case_id,
        "timestamp_utc": now_utc(), "dpop_enabled": str(configuration == "C2").lower(),
        "jti_cache_enabled": "", "protected_action_completed": "false",
        "message_delivered_to_recipient": "false", "censored": "false",
    })
    return row


def write_rows(path: str, rows: list[dict]) -> None:
    exists = os.path.exists(path)
    with open(path, "a", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=SCHEMA, extrasaction="ignore")
        if not exists:
            w.writeheader()
        w.writerows(rows)
    print(f"wrote {len(rows)} row(s) to {path}")


class TokenProvider:
    """Fresh token per call when configured; otherwise the operator-supplied env token."""

    def __init__(self, dpop_key=None):
        self.dpop_key = dpop_key
        self.token_url = os.environ.get("LAB_TOKEN_URL", "")
        self.mode = "issuer" if self.token_url else "env-token"

    def get(self, username: str | None = None, dpop_key=None) -> str:
        """dpop_key overrides the provider default — each synthetic user binds
        tokens to THEIR OWN key (multi-user C2 correctness)."""
        if not self.token_url:
            tok = os.environ.get("LAB_ACCESS_TOKEN", "")
            if not tok:
                raise RuntimeError(
                    "No token source: set LAB_TOKEN_URL (+LAB_CLIENT_ID/-SECRET/-USERNAME/-PASSWORD) "
                    "or LAB_ACCESS_TOKEN. See client/lab_common.py.")
            return tok
        data = {
            "grant_type": os.environ.get("LAB_GRANT", "password"),
            "client_id": os.environ.get("LAB_CLIENT_ID", ""),
            "client_secret": os.environ.get("LAB_CLIENT_SECRET", ""),
            "username": username or os.environ.get("LAB_USERNAME", "victim"),
            "password": os.environ.get("LAB_PASSWORD", ""),
            "scope": "openid",
        }
        headers = {}
        key = dpop_key if dpop_key is not None else self.dpop_key
        if key is not None:  # token-request proof (RFC 9449 §5): no ath
            headers["DPoP"] = dpop_proof(key, "POST", self.token_url)
        r = requests.post(self.token_url, data=data, headers=headers, timeout=10)
        r.raise_for_status()
        return r.json()["access_token"]


def protected_action_completed(response: requests.Response) -> bool:
    """Success = protected data actually returned (never status-code-only)."""
    if response.status_code != 200:
        return False
    try:
        return response.json().get("data") == "SYNTHETIC-PROTECTED-DATA"
    except ValueError:
        return False
