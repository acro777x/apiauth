# Research-paper figures

**Paper:** *The Zombie Token: WebSocket Revocation Survival After JWT Revocation — C1 Bearer vs C2 DPoP*
**Author:** Ashish Kumar · **30 Dec 2026**

All figures live in the root-level `graphs/` folder (outside `testing/`):

- `graphs/fig1_replay_wilson.pdf`, `.png` — empirical plot
- `graphs/fig2_counts_120s.pdf`, `.png` — empirical plot
- `graphs/fig3_long_arm_900s.pdf`, `.png` — empirical plot
- `graphs/fig4_km_baseline.pdf`, `.png` — empirical plot
- `graphs/fig5_replication.pdf`, `.png` — empirical plot
- `graphs/fig6_architecture.mmd` … `graphs/fig10_study_design.mmd` — Mermaid source

Empirical plots are regenerated from the archived CSVs by
`python3 scripts/generate_figures.py` (matplotlib + numpy). No values are hard-coded;
every bar, interval, tick, and curve is computed from `data/raw/study-*.csv` and
`data/raw/deep-*.csv`. All five PNGs were visually inspected before this commit;
overlapping labels, legend collisions, an overlapping Kaplan–Meier pair, and a truncated
axis were found and corrected.

IEEE-layout notes: fonts are serif 8 pt, all distinctions use greyscale, line style, or
hatching, and PDFs embed Type 42 fonts. Embed the PDFs directly in LaTeX; export the
`.mmd` files with `mmdc -i graphs/fig6_architecture.mmd -o graphs/fig6_architecture.pdf -b white`
if vector Mermaid output is needed.

---

## Figure 1 — Stolen-token replay (RQ1)

**File:** `graphs/fig1_replay_wilson.pdf`
**Caption:** *Stolen-token replay success on protected HTTP requests and new WebSocket
handshakes, with 95% Wilson confidence intervals. C1 bearer: 100/100 (HTTP) and 100/100
(new WS); C2 DPoP: 0/100 (no proof), 0/50 (wrong-key proof), and 0/100 (new WS).*
**CSVs:** `study-e1-c1.csv`, `study-e1-c2.csv`, `study-e1-c2-wrongkey.csv`, `study-e2-c1.csv`, `study-e2-c2.csv`.

## Figure 2 — Delivered messages after revocation in 120 s (RQ2 headline)

**File:** `graphs/fig2_counts_120s.pdf`
**Caption:** *Protected messages delivered to a distinct second user after server-side
revocation within a 120 s window at 2 msg/s. Median, interquartile range, and min–max are
shown for 30 runs per baseline and mitigation cell (10 for periodic). All baseline runs
were right-censored at the cap.*
**CSVs:** `deep-e3-a-c1-baseline-120s.csv`, `deep-e3-a-c2-baseline-120s.csv`,
`deep-e3-a-c1-closeonrevoke-120s.csv`, `deep-e3-a-c2-closeonrevoke-120s.csv`,
`deep-e3-a-c1-permessage-120s.csv`, `deep-e3-a-c1-periodic-120s.csv`.

## Figure 3 — 15-minute long-observation arm

**File:** `graphs/fig3_long_arm_900s.pdf`
**Caption:** *Messages delivered after revocation in the 900 s observation arm (n = 5 per
configuration, 2 msg/s). All ten runs remained right-censored at the cap despite token
expiry at 300 s (plus approximately 60 s validator skew); median = 1,634 messages in both
C1 and C2.*
**CSVs:** `deep-e3-a-c1-long-900s.csv`, `deep-e3-a-c2-long-900s.csv`.

## Figure 4 — Kaplan–Meier open-socket survival

**File:** `graphs/fig4_km_baseline.pdf`
**Caption:** *Kaplan–Meier estimate of open-socket survival after revocation for the two
30 × 120 s baseline cells, shown in separate panels. Vertical ticks mark right-censored
runs at the observation cap; no termination event occurred before the cap in either
configuration (median not reached).*
**CSVs:** `deep-e3-a-c1-baseline-120s.csv`, `deep-e3-a-c2-baseline-120s.csv`.

## Figure 5 — Four-system independent replication

**File:** `graphs/fig5_replication.pdf`
**Caption:** *Median post-revocation delivered messages across four independent Spring Boot
WebSocket applications (10 runs × 30 s cap, 2 msg/s each): A internal raw WebSocket, B
STOMP, C modern raw WebSocket, D modern STOMP rooms. Every baseline run was right-censored;
every mitigation cell delivered zero messages.*
**CSVs:** `study-e3-{a,b,c,d}-c1-baseline-30s.csv` and corresponding mitigation CSVs.

---

## Figure 6 — System architecture

**Source:** `graphs/fig6_architecture.mmd`
**Caption:** *Experimental architecture. The OIDC issuer supplies synthetic tokens; the
Python harness plays legitimate client, thief, and recipient. The Spring Boot resource
server exposes protected HTTP and WebSocket interfaces backed by an application-level
revocation denylist and connection registry.*

```mermaid
flowchart LR
    ISS[Keycloak 26.0.1
realm lab, TTL 300 s] -->|access token| HAR
    subgraph HAR[Python harness]
        V[victim client]
        T[thief: token only]
        R[recipient: second user]
    end
    subgraph SUT[Spring Boot resource server]
        HTTP[HTTP GET /api/protected]
        WS[WebSocket / STOMP]
        DEN[jti denylist and socket registry]
    end
    V --> HTTP
    V --> WS
    T --> HTTP
    T --> WS
    R --> WS
    HTTP --> DEN
    WS --> DEN
    DEN --> CSV[per-run CSV log]
    CSV --> ANA[Wilson CI, Kaplan-Meier, delivered counts]
```

## Figure 7 — Admission control: C1 bearer vs C2 DPoP

**Source:** `graphs/fig7_admission.mmd`
**Caption:** *Request admission in C1 and C2. Under bearer authentication, possession of the
token suffices for the thief. Under DPoP (RFC 9449), the resource server validates the
proof against the token's `cnf.jkt` binding and rejects token-only presentations.*

```mermaid
sequenceDiagram
    participant C as Client or thief
    participant AS as Authorization server
    participant RS as Resource server
    Note over C,RS: C1 bearer
    AS->>C: access token
    C->>RS: Authorization Bearer token
    RS->>C: protected action completed
    Note over C,RS: C2 DPoP (RFC 9449)
    C->>AS: token request with DPoP proof
    AS->>C: access token with cnf.jkt
    C->>RS: Authorization DPoP token plus proof
    RS->>RS: check typ alg signature htm htu iat ath cnf.jkt jti
    RS->>C: allow if proof valid
    C->>RS: stolen token without private key
    RS->>C: 401 reject
```

## Figure 8 — Revocation-survival measurement protocol

**Source:** `graphs/fig8_protocol.mmd`
**Caption:** *Timeline of the primary E3 experiment. Ten baseline messages must reach the
recipient before revocation; the server-side logout event defines t_rev; a fixed-rate
sender (2 msg/s, ±0.5 s resolution) continues until rejection, socket closure, or the
observation cap. Success is recipient-side delivery of a unique message ID.*

```mermaid
sequenceDiagram
    participant V as Victim socket
    participant S as Server and denylist
    participant R as Recipient socket
    V->>R: 10 baseline messages
    V->>S: POST logout -> denylist jti -> t_rev
    loop 2 msg/s until cap or failure
        V->>S: post-revoke message with unique ID
        S->>R: forward message
    end
    Note over R: baseline: cap reached, right-censored
    Note over S,V: mitigated: close 4401 or reject on denylist check
```

## Figure 9 — Mitigation design space

**Source:** `graphs/fig9_mitigations.mmd`
**Caption:** *Connection-lifecycle mitigation modes evaluated under the same revocation
event. Close-on-revoke and per-message denylist checks eliminated observed post-revocation
delivery; periodic 5 s revalidation bounded delivery to a median of six messages in 120 s.*

```mermaid
flowchart LR
    REV[Revocation event] --> MODE{Server WebSocket mode}
    MODE -->|baseline| B[no re-check: 218 msgs in 120 s]
    MODE -->|periodic 5 s| P[timer re-check: 6 msgs, 2.21 s]
    MODE -->|per-message| M[denylist check per frame: 0 msgs]
    MODE -->|close-on-revoke| C[logout closes socket 4401: 0 msgs]
```

## Figure 10 — Cross-implementation study design

**Source:** `graphs/fig10_study_design.mmd`
**Caption:** *Study allocation across four independent implementations. System A carries the
full comparative design (RQ1, RQ2, four mitigations, 120 s and 900 s arms); Systems B, C,
and D replicate the primary RQ2 result and one mitigation under identical timing and
recipient-delivery criteria.*

```mermaid
flowchart TD
    subgraph A[System A: internal raw WebSocket]
        A1[C1 vs C2: E1/E2 100 trials, E4 30 runs]
        A2[30 x 120 s baseline and 5 x 900 s long arm]
        A3[30 x 120 s mitigations, 10 x 120 s periodic]
    end
    subgraph BCD[Systems B, C, D: independent replications]
        B1[B: callicoder STOMP @2b708dd]
        B2[C: gaofangyu raw WS @157c19e]
        B3[D: buildswitharpit STOMP @41cac1a]
        B4[10 x 30 s baseline plus 10 x 30 s mitigation each]
    end
    A1 --> SYN[shared CSV schema and cell-wise analysis]
    A2 --> SYN
    A3 --> SYN
    B4 --> SYN
```
