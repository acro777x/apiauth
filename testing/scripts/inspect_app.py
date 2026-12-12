"""Phase 0 inspection (VERIFY.md #3/#4): grep an existing app for its WS/auth design.
Usage: python scripts/inspect_app.py <app-dir> [--max-results 60]
Answers: raw WS or STOMP? Handshake vs first-message vs cookie auth? Where is logout?
Stdlib only. Read-only.
"""
import argparse
import re
import sys
from pathlib import Path

PATTERNS = {
    "raw_ws_config": r"WebSocketConfigurer|addHandler\s*\(|TextWebSocketHandler|BinaryWebSocketHandler",
    "server_endpoint": r"@ServerEndpoint|javax\.websocket|jakarta\.websocket",
    "stomp": r"registerStompEndpoints|StompEndpointRegistry|ChannelInterceptor|SimpMessagingTemplate",
    "handshake_auth": r"HandshakeInterceptor|beforeHandshake|ServerHttpRequest",
    "ws_auth_first_message": r"CONNECT|nativeHeaders|StompHeaderAccessor",
    "logout_revocation": r"logout|revoke|revocation|denylist|blocklist|blacklist",
    "security_chain": r"SecurityFilterChain|authorizeHttpRequests|oauth2ResourceServer|permitAll",
    "ticket_or_query_token": r"ticket|access_token\s*=|query.*token|token.*query",
    "keycloak": r"keycloak|Keycloak|issuer-uri|realm",
}
SKIP_DIRS = {".git", ".venv", "venv", "node_modules", "target", "build", "__pycache__", ".pytest_cache"}
SUFFIXES = {".java", ".kt", ".yml", ".yaml", ".properties", ".xml", ".gradle", ".js", ".ts", ".py", ".md"}


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")  # Windows cp1252 consoles choke on unicode in source hits
    ap = argparse.ArgumentParser()
    ap.add_argument("app_dir")
    ap.add_argument("--max-results", type=int, default=60)
    args = ap.parse_args()
    root = Path(args.app_dir).resolve()
    if not root.exists():
        sys.exit(f"not found: {root}")
    compiled = {k: re.compile(v) for k, v in PATTERNS.items()}
    hits = {k: [] for k in PATTERNS}
    build_files = []
    for p in root.rglob("*"):
        if any(part in SKIP_DIRS for part in p.parts):
            continue
        if p.name in ("pom.xml", "build.gradle", "build.gradle.kts", "docker-compose.yml", "docker-compose.yaml"):
            build_files.append(str(p.relative_to(root)))
        if p.is_file() and p.suffix.lower() in SUFFIXES:
            try:
                lines = p.read_text(encoding="utf-8", errors="ignore").splitlines()
            except OSError:
                continue
            for n, line in enumerate(lines, 1):
                stripped = line.lstrip()
                if stripped.startswith(("*", "//", "/*")):
                    continue  # heuristics read code, not doc comments (avoids STOMP mentions in javadoc)
                for name, rx in compiled.items():
                    if rx.search(line) and len(hits[name]) < args.max_results:
                        hits[name].append(f"{p.relative_to(root)}:{n}: {line.strip()[:160]}")

    print(f"== Phase-0 inspection: {root}")
    print(f"build/compose files: {build_files or 'NONE FOUND'}")
    for name in PATTERNS:
        print(f"\n-- {name} ({len(hits[name])} shown)")
        for h in hits[name][:15]:
            print(f"   {h}")
    raw, stomp = bool(hits["raw_ws_config"] or hits["server_endpoint"]), bool(hits["stomp"])
    verdict = "STOMP (auth likely at CONNECT — HTTP DPoP filter will NOT see it)" if stomp and not raw else \
              "RAW WebSocket (handshake is HTTP GET — security filter chain applies)" if raw and not stomp else \
              "MIXED / UNKNOWN — read the hits above; do not guess (DECISIONS ②)"
    print(f"\nVERDICT (provisional, confirm by reading code): {verdict}")
    print("Next: fill docs/SYSTEM_FACTS.md from these hits, then run VERIFY #4 (logout -> reuse old token).")


if __name__ == "__main__":
    main()
