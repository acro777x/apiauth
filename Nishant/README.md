# Cookie-Based Authentication — Research Papers

A curated collection of research papers on **Cookie-Based Authentication**, HTTP cookies, web session management, cookie security, CSRF/SameSite protections, session integrity, and related authentication-system security.

This collection supports an academic research study of how browser cookies maintain authenticated sessions, how session identifiers can be attacked, how browser and server-side protections work, and where practical implementations remain vulnerable.

> **Scope:** The uploaded papers primarily concern browser cookies and web sessions. They are not a collection of DPoP or mTLS standards. Some papers address broader authentication policy or privacy topics and are included as supporting context.

## Research Areas

- HTTP cookies and stateful web sessions
- Authentication-cookie lifecycle: login, renewal, logout, and invalidation
- Cookie attributes: `Secure`, `HttpOnly`, `SameSite`, `Domain`, and `Path`
- Cookie prefixes: `__Host-` and `__Secure-`
- Cross-Site Request Forgery (CSRF) and Cross-Origin Request Forgery (CORF)
- Cross-Site Scripting (XSS), cookie theft, session hijacking, and session fixation
- Cookie confidentiality and integrity
- Browser inconsistencies and SameSite deployment
- Server-side session handlers and session storage
- Cryptographic protection and key-exchange proposals for HTTP cookies
- Authentication-system interactions, account recovery, and federation
- Privacy, tracking, and cookie lifecycle compliance

---

## Research Papers

### 1. Cookie and Web Session Fundamentals

- **`ICSSA.2017.9.pdf` — Cookies and Sessions: A Study of What They Are, How They Work, and How They Can be Stolen** (2017)  
  Kenneth LaCroix, Yin L. Loo, and Young B. Choi.  
  *2017 International Conference on Software Security and Assurance (ICSSA).*  
  DOI: [10.1109/ICSSA.2017.9](https://doi.org/10.1109/ICSSA.2017.9)  
  Introduces HTTP cookies and sessions and demonstrates session hijacking in a controlled virtual lab.

### 2. Web Session Security and Integrity

- **`j.cose.2021.102472.pdf` — Measuring Web Session Security at Scale** (2021)  
  Stefano Calzavara, Hugo Jonker, Benjamin Krumnow, and Alvise Rabitti.  
  *Computers & Security*, Volume 111, Article 102472.  
  DOI: [10.1016/j.cose.2021.102472](https://doi.org/10.1016/j.cose.2021.102472)  
  Large-scale empirical analysis of login, post-login, authentication-cookie handling, and logout security across 6,124 sites.

- **`compsec21.pdf` — Measuring Web Session Security at Scale** (preprint/source version)  
  Stefano Calzavara, Hugo Jonker, Benjamin Krumnow, and Alvise Rabitti.  
  This uploaded file appears to be an earlier preprint/source version of the same study also supplied as `j.cose.2021.102472.pdf`. Keep both if you need to preserve the original downloaded source files; avoid treating them as two independent studies in the literature review.

- **`usenixsecurity23-squarcina.pdf` — Cookie Crumbles: Breaking and Fixing Web Session Integrity** (2023)  
  Marco Squarcina, Pedro Adão, Lorenzo Veronese, and Matteo Maffei.  
  *32nd USENIX Security Symposium (USENIX Security 23).*  
  [USENIX paper page](https://www.usenix.org/conference/usenixsecurity23/presentation/squarcina)  
  Studies cross-browser cookie-integrity attacks, session fixation, CORF, and vulnerabilities in web frameworks; reports 12 CVEs and 27 vulnerability disclosures.

### 3. Session Management and Cryptographic Protection

- **`TSP_CMC_52405.pdf` — Design of an Efficient and Provable Secure Key Exchange Protocol for HTTP Cookies** (2024)  
  Waseem Akram, Khalid Mahmood, Hafiz Burhan ul Haq, Muhammad Asif, Shehzad Ashraf Chaudhry, and Taeshik Shon.  
  *Computers, Materials & Continua*, Volume 80, Issue 1.  
  DOI: [10.32604/cmc.2024.052405](https://doi.org/10.32604/cmc.2024.052405)  
  Proposes an Elliptic Curve Cryptography (ECC)-based protocol intended to protect HTTP-cookie confidentiality and integrity while reducing computation, storage, and communication costs.

- **`ICSSAS64001.2024.10760616.pdf` — A Secure Approach for Strengthening Session Management with Custom Session Handlers** (2024)  
  Kumaran U, Gurupriya M, Annem Gnaneswara Reddy, G Nithin, and Kodati Bhanusri.  
  *Proceedings of the 2nd International Conference on Self Sustainable Artificial Intelligence Systems (ICSSAS 2024).*  
  DOI: [10.1109/ICSSAS64001.2024.10760616](https://doi.org/10.1109/ICSSAS64001.2024.10760616)  
  Discusses custom server-side session handlers, session creation and validation, expiration, session hijacking, and fixation prevention.

- **`1-s2.0-S0167404824000725-main.pdf` — Enforcing Security Policies on Interacting Authentication Systems** (2024)  
  Francesco Buccafurri, Vincenzo De Angelis, Sara Lazzaro, and Andrea Pugliese.  
  *Computers & Security*, Volume 140, Article 103771.  
  DOI: [10.1016/j.cose.2024.103771](https://doi.org/10.1016/j.cose.2024.103771)  
  Develops a formal framework and protocol for maintaining coherent security policies across interacting authentication systems, including account recovery and federated authentication. This is broader authentication research, not a cookie-only protocol.

### 4. Cookie Privacy, SameSite, and Browser Deployment

- **`3708515.pdf` — Crumbled Cookies: Exploring E-commerce Websites’ Cookie Policies with Data Protection Regulations** (2025)  
  Nivedita Singh, Yejin Do, Yongsang Yu, Imane Fouad, Jungrae Kim, and Hyoungshick Kim.  
  *ACM Transactions on the Web*, Volume 19, Issue 1, Article 5.  
  DOI: [10.1145/3708515](https://doi.org/10.1145/3708515)  
  Examines 44,323 cookies collected from 360 e-commerce websites across 18 countries, studying tracking, cookie lifecycles, XSS exposure, CSRF measures, and regulatory compliance.

- **`Trustcom66490.2025.00249.pdf` — Towards a Deep Understanding and Practical Guideline on the SameSite Policy** (2025)  
  Shuang Wu, Ying Yu, Yan Liu, Xiangyu Gao, and Zhe Qu.  
  *2025 IEEE 24th International Conference on Trust, Security and Privacy in Computing and Communications (TrustCom).*  
  DOI: [10.1109/Trustcom66490.2025.00249](https://doi.org/10.1109/Trustcom66490.2025.00249)  
  Studies SameSite browser inconsistencies, whether SameSite can replace anti-CSRF tokens, XS-Leaks mitigations, and developer understanding; proposes context-aware configuration guidance.

### 5. Browser-Side Cookie Theft

- **`SoutheastCon56624.2025.10971691.pdf` — Exploiting DPAPI and Local State Decryption for Web Cookie Session Theft in Cross-Device Chrome Migrations** (2025)  
  Kyle Herman and Lei Chen.  
  *SoutheastCon 2025.*  
  DOI: [10.1109/SOUTHEASTCON56624.2025.10971691](https://doi.org/10.1109/SOUTHEASTCON56624.2025.10971691)  
  Examines browser-session theft involving Windows DPAPI-protected Chrome data and explains how stolen session identifiers can undermine password and MFA protections.

---

## Suggested Reading Order

1. Start with cookie and session fundamentals: LaCroix et al. (2017).
2. Understand real-world session failures: Calzavara et al. (2021).
3. Study integrity attacks and browser protections: Squarcina et al. (2023).
4. Examine protocol and server-side proposals: Akram et al. (2024) and Kumaran et al. (2024).
5. Expand to interacting authentication systems: Buccafurri et al. (2024).
6. Review cookie practices at scale: Singh et al. (2025).
7. Study SameSite deployment and trade-offs: Wu et al. (2025).
8. Consider endpoint/browser compromise: Herman and Chen (2025).

## Important Research Distinctions

- **Cookie vs. session:** A cookie is a browser-managed HTTP state and request-transport mechanism. A session is application-managed state associated with a client, often referenced by a session identifier stored in a cookie.
- **Cookie flags vs. server-side controls:** `HttpOnly`, `Secure`, and `SameSite` constrain browser behavior; they do not replace sound server-side session lifecycle and authorization checks.
- **CSRF vs. cookie theft:** CSRF abuses automatic credential attachment to cause unwanted actions. Cookie theft obtains a valid credential and can enable direct session impersonation.
- **Research proposals vs. deployed standards:** The ECC protocol and custom session-handler papers propose approaches. Assess their claims against their stated threat models and reported evidence; do not assume that a proposal is a deployed browser or industry standard.
- **Scope:** These papers do not provide a complete comparison of cookie sessions with OAuth 2.0, OpenID Connect, JWT, DPoP, or mutual TLS. Those topics require their own standards and literature review.

## Suggested Repository Structure

```text
apiauth/
├── README.md
├── papers/
│   ├── 1-s2.0-S0167404824000725-main.pdf
│   ├── 3708515.pdf
│   ├── compsec21.pdf
│   ├── ICSSA.2017.9.pdf
│   ├── ICSSAS64001.2024.10760616.pdf
│   ├── j.cose.2021.102472.pdf
│   ├── SoutheastCon56624.2025.10971691.pdf
│   ├── Trustcom66490.2025.00249.pdf
│   ├── TSP_CMC_52405.pdf
│   └── usenixsecurity23-squarcina.pdf
└── notes/
    └── (literature review, notes, and research synthesis)
```

## Academic Use

Use the original papers as the source of truth when extracting methods, results, limitations, and page references. Cite each paper in the final report using the citation style required by your institution. Do not infer experimental results or claim that a proposed protocol is deployed or standardized unless the source establishes that fact.

---

**Topic:** Cookie-Based Authentication  
**Repository:** [acro777x/apiauth](https://github.com/acro777x/apiauth)  
**Collection:** 10 uploaded PDF files (including the preprint/final-version pair for *Measuring Web Session Security at Scale*)
