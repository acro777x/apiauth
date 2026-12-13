# Chat analysis — `api auth research.json` (78 msgs, 17 Nov–13 Dec 2026, Qwen)

Extracted transcript: `docs/chat-transcript.txt`. This file: what the chat did,
how the system/tests work, and what still needs doing. Code in `testing/`/`app/`
was built in the OpenCode session *after* this chat (smoke-verified only).

## 1. What work is done (in the chat itself)
- **Literature & critique (Msg 2–10, 35–38, 57–60):** original "hybrid blockchain +
  session/JWT/OAuth2" paper analysed; blockchain headline refuted analytically
  (hash of a stolen token can't distinguish thief from owner) → dropped as
  implementation, kept as related-work critique. Hybrid DPoP+JWT literature and an
  IEEE TIFS paper checked. eMudhra incidents classified as *motivation only*
  (captured token+proof replay → jti cache matters; revocation-propagation mirror),
  not the research problem.
- **Proposal artifacts generated:** 14-page PDF (Msg 12), HTML proposal (Msg 14),
  Word/.tex versions (`Downloads/research_proposal.docx/.tex`, `research proposal api.html`),
  separate mentor brief (Msg 32), lesson plan to present own proposal (Msg 34).
  Title evolved: "Does Hybrid API Authentication Need a Blockchain?" →
  "Still Exposed After Binding…" (Msg 66, 4-config) → "Does DPoP Close the
  WebSocket Gap?" (Msg 70) → blueprint "The Zombie Token…" (Msg 72 doc).
- **Learning track for Ashish (Msg 15–24, 40, 45–56)** — note: the source chat calls him
  "Angel/Angel Tambi"; Ashish confirmed 13 Dec 2026 that is the other AI's mishearing
  hallucination. His name is **Ashish Kumar**. API/HTTP anatomy, OAuth2+OIDC,
  JWS→JWE (headers, `alg`, `p2c`, `zip`), then Token Time Bomb (NDSS) taught fully.
  Key correction (Msg 56): "43 things" = **43 libraries tested on the authors' own
  server, no live sites touched** — the ethical template for this lab.
- **Team split fixed in chat (Msg 39–42):** Ashish = JWT (chat wrongly calls him Angel),
  Katyayani = OAuth2/OIDC, Rajnish = DPoP, Nishant = cookies/sessions. Blueprint table
  also says Ashish = JWT/C1 — consistent once the hallucinated name is removed.
- **Scope locked (Msg 61–70) + study-design doc created (Msg 72)** → became the
  blueprint. Msg 74 = refinement review; Msg 76 = blueprint explained; Msg 78 =
  app-source verdict (below). **No lab code/tests were run inside that chat.**

## 2. How things work (the system-under-study, per chat Msg 66/72/76)
Alice logs in → token → WS opens. Two separate questions, never conflated:
1. **Stolen-token replay (through the door):** thief copies token. C1 bearer → in.
   C2 DPoP (`cnf.jkt` binding + per-request proof) → rejected without private key.
2. **Open-socket revocation (already inside the room):** token revoked while WS open.
   HTTP stops fast (denylist), but messages may keep flowing — the "zombie" gap.
   This is the headline (E3/TC-09). Success = message *delivered to second user*,
   never HTTP 200. Fairness rule: C1→C2 changes *only* the lock (same TTL/host/traffic).
Stack suites: Spring Boot chat app (HTTP + raw WS) · Keycloak issuer (Code+PKCE) ·
server-side `jti` denylist (in-memory/Redis) · socket registry · Python
victim/attacker/recipient clients · k6/JMeter (stretch E5).

## 3. The tests (final blueprint version, Msg 72/76 — supersedes Msg 66 M1–M4)
Experiments: **E1** HTTP token replay (100/cell) · **E2** new-WS-handshake replay (100) ·
**E3** open-WS revocation survival (30, capped 120s, 2 msg/s ⇒ ±0.5s) ·
**E4** HTTP revocation delay poll 100ms (30) · E5 load 100/300/500 RPS (stretch) ·
E6 proof replay ±jti cache (stretch).
Test cases TC-01…16: controls TC-01 valid HTTP, TC-02 valid WS, TC-06 forged→401,
TC-07 expired→401 (Bucket A, first); attacks TC-03/04/05/08/09/10/12/13 (B);
TC-11 close-on-revoke mitigation≈0, TC-14/15 performance, TC-16 cookie-bypass (C).
Theories T1–T7 each map to TCs with pass criteria (e.g. T3: survival>0 both configs;
T4: HTTP≈0 vs WS>0 vs TC-11≈0). Two deadline framings exist in chat — Msg 66:
proposal 31 Dec 2026 + full paper 7 Mar 2027 (4 configs C1–C4); Msg 67–70 (user
corrected): **full paper 31 Dec 2026** (2 configs). Current lab implements the latter.

## 4. What still needs doing (from the chat's own final messages)
1. **App source decision (Msg 78, unapplied):** adopt a small public Spring Boot
   **raw-WS** chat app passing R1–R8 within a 4-hour gate (A→B delivery proven,
   no external broker), pin commit — OR keep self-built app **and replicate
   TC-09/E3 (~5 runs) on a second independent app** to kill the
   "you built the bug you found" objection. Current `testing/app` is self-built
   only → replication (or adoption) is still owed.
2. **Phase 0 inspection (Msg 74/76):** grep real app (raw vs STOMP, auth point),
   logout→reuse-old-token test, Keycloak DPoP-support check for pinned version,
   Spring native DPoP check, CVE-2026-41707 advisory read. Fill SYSTEM_FACTS.
3. **Admin blockers:** supervisor (was "still searching") and team-written confirmation
   of roles/deadline. (Name resolved: user is Ashish Kumar, 13 Dec 2026; "Angel" was a
   hallucination in the source chat. Deadline: Ashish confirmed **31 Dec 2026 full paper**.)
4. **Literature merge:** 4 tracks' reading notes → related-work/gap matrix;
   verify "60%" (Lafarga Poyo) and "8–9%" (Soni) from primaries before citing.
5. **Lab execution Phases 2–7 (Msg 76 Part 8):** controls first (TC-07 expired-token
   still SKIP in smoke), then study-scale E1–E4 (100/100/30/30, 120s cap — smoke
   used n≤5, 10s cap), E5/E6 stretch, Dec-27 fallback gate (C2 not genuinely
   working → Fallback A bearer-only paper with TC-11 + per-message-check).
