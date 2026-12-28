# Environment explained from basics — what was set up, and how to redo it yourself

Written for Ashish (13 Dec 2026). No step below needs Docker. Everything was done
inside your Downloads folder + one portable tool in Temp. Nothing was installed
system-wide, and all test servers were stopped afterwards (ports 8080/18081 free).

## 0. The big picture: 3 programs on ONE laptop
Think of one building with 3 offices, all running on your machine at the same time:
| Office | Program | Address | Job |
|---|---|---|---|
| Passport office | Lab issuer (`tools/lab_issuer.py`) | http://127.0.0.1:18081 | Gives/sells tokens ("passes") to synthetic users victim/recipient |
| The building | Spring Boot app (`app/`) | http://127.0.0.1:8080 | HTTP door `/api/protected` + WebSocket door `/ws` |
| Testers | Python scripts (`client/scripts/`) | — (they connect to the above) | Victim, thief (attacker), recipient — they run the attacks and record CSV results |
`127.0.0.1` = "this same laptop" (localhost). `:8080` = the door number (port).
Real study replaces the passport office with **Keycloak**; the building stays.

## 1. What was already on your laptop (I did not install these)
- **Python 3.14** — runs the tester scripts. Check: `python --version`
- **Java 17 (Temurin)** — runs the Spring Boot building. Check: `java -version`
- **git** — version control / GitHub push.
Missing: Docker, Maven, GitHub CLI (`gh`). That is why the steps below exist.

## 2. What I created last night, step by step
### Step A — Folder structure
`api auth/` with `app/` (building), `client/` (testers), `scripts/`, `environment/`,
`config/`, `docs/`, `data/raw/` (results), `tools/` (lab issuer). Just folders + files.

### Step B — Python "testers' toolbox" (called a venv)
A venv is an isolated folder `client/.venv/` containing Python packages ONLY for
this project (like a personal toolbox — deleting it breaks nothing else).
```
cd "api auth\client"
python -m venv .venv                      # create the toolbox
.\.venv\Scripts\Activate.ps1              # open it (prompt shows (.venv))
pip install -r requirements.txt           # install: jwcrypto (signs DPoP proofs),
                                          # cryptography, websocket-client, requests, pytest
pytest tests/ -v                          # 9 self-tests -> all passed
```
Rule: never use the global Python for this project; always activate `.venv` first.
(`scripts/setup_local.ps1` now automates Steps B–C.)

### Step C — Maven, the Java builder (portable, not installed)
Maven compiles Java code and downloads its libraries (Spring etc.) from the internet
on first build. Your laptop had no Maven, so I downloaded the official zip to
`%TEMP%\opencode\apache-maven-3.9.9` and ran `mvn.cmd` from there. No admin rights,
no system change. Alternative for you: install Maven or Docker once, properly.
**Update 13 Dec 2026: Maven is now properly installed** — Apache Maven 3.9.11 at
`%LOCALAPPDATA%\Programs\apache-maven-3.9.11`, its `bin` added to your USER PATH
(GitHub release URL 404'd; official archive.apache.org zip used). Open a NEW terminal
and `mvn -version` should work (already-open terminals/this agent shell keep the old
PATH). Docker Desktop install attempted same day via winget (see LAB_MANUAL Step 28).
```
& "C:\Users\ashis\AppData\Local\Temp\opencode\apache-maven-3.9.9\bin\mvn.cmd" -B package -DskipTests
# result: app/target/api-auth-0.1.0-SNAPSHOT.jar  ("BUILD SUCCESS" = the building compiled)
```

### Step D — Start the passport office + the building (both were stopped after)
Environment variables = sticky notes telling the building where the passport office is:
`JWT_ISSUER`, `JWT_JWK_SET_URI` (office address), `JWT_AUDIENCE=api-auth`,
`DPOP_ENABLED=false|true` (C1 lock vs C2 lock), `WS_MODE=baseline|close-on-revoke|per-message-check`.
```
python tools\lab_issuer.py --port 18081                     # terminal 1 (smoke ONLY: any password works)
$env:JWT_ISSUER="http://127.0.0.1:18081/realms/lab"          # ...other notes as in README...
java -jar app\target\api-auth-0.1.0-SNAPSHOT.jar             # terminal 2
# check building is alive: http://127.0.0.1:8080/actuator/health  -> {"status":"UP"}
```

### Step E — Run controls FIRST, then attacks (exact order used)
```
$env:LAB_BASE="http://127.0.0.1:8080"; $env:LAB_TOKEN_URL="http://127.0.0.1:18081/realms/lab/protocol/openid-connect/token"
python client\scripts\valid_controls.py --config bearer     # TC-01/02/06 must PASS (TC-07 needs an expired token)
python client\scripts\valid_controls.py --config dpop
python client\scripts\replay_http.py --config bearer --trials 5 --out data\raw\smoke-....csv
python client\scripts\open_socket_revocation.py --config bearer --runs 1 --cap-seconds 10 --out ...
python ..\scripts\analyze_results.py data\raw\*.csv         # Wilson % + Kaplan-Meier, prints report
```
Smoke findings (small runs, NOT paper data): bearer stolen token worked 5/5, DPoP blocked
0/5, proof-replay blocked by cache, HTTP revoke ~0.03s, open socket kept working ≥9s in
both configs, close-on-revoke mitigation → 0.0s. Three real bugs were found+fixed this way
(DER length, DPoP scheme resolver, per-user DPoP keys).

## 3. Try it yourself (15 minutes, basics path)
1. Open PowerShell in `api auth\client`, activate `.venv`, run `pytest tests/ -v` → see 9 passed.
2. Run `scripts\setup_local.ps1` (from `api auth\`) → creates/updates toolbox + Maven if missing.
3. Start issuer + app (Step D), open http://127.0.0.1:8080/actuator/health in browser.
4. Run valid_controls (Step E). Only when ALL PASS do attack numbers mean anything.
5. Stop both servers (Ctrl+C in their terminals). Check: ports free again.

## 4. What is NOT set up yet (honest list)
- Real **Keycloak** (only the smoke issuer ran) — VERIFY #1 decides if its version can do DPoP.
- **Docker** — now installed and verified (13 Dec 2026, LAB_MANUAL Steps 28–29): Docker Desktop
  4.102.0 via winget, CLI 29.10.1 + Compose v5.8.1, daemon + hello-world PASS, and the compose
  stack (Postgres + Keycloak realm `lab` via `scripts/setup_keycloak.py` + System A app) ran
  with controls ALL PASS. Containers were left running (app :8080, Keycloak :8081).
- **Redis** denylist (in-memory used; fine for 1 replica).
- GitHub CI configured (`.github/workflows/ci.yml`: python-tests, java-build, adopted-build,
  system-c-build JDK17, system-d-build JDK21); `gh auth setup-git` fixed Linux push 28 Dec,
  branch `lab-work` pushed (commit `12ca12c`). Check Actions UI for run status — do not cite
  unobserved CI passes.
- Study-scale runs (100/30 trials, 120s cap) — smoke used ≤5 trials, 10s cap.

## 5. Word helper
**venv** personal Python toolbox · **pip** downloads Python packages ·
**Maven** downloads/compiles Java · **jar** the compiled Java program (one file) ·
**env var** a setting passed to a program (`$env:NAME="value"` in PowerShell) ·
**port** door number on your laptop · **localhost/127.0.0.1** your own laptop.
