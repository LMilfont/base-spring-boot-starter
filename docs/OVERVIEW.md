# Executive Overview

**In one sentence:** This open-source (Apache 2.0) starter is a ready-made connector that lets banks and fintechs send, receive, and track digital dollar (USDC) payments—without building blockchain infrastructure or hiring blockchain specialists.

## What Is This Project?

Think of it as an adapter between two worlds.

On one side are the systems most financial institutions already run: business applications built on **Java** and **Spring Boot**, the standard toolkit for enterprise software. On the other side are **public blockchains**, the shared ledgers where digital dollars now move. The two speak different languages.

This project is the translator. It plugs into an existing Spring Boot application and gives it three business capabilities:

- **Pay:** send a single payment, or thousands in one controlled batch (payroll, supplier payouts, customer rewards).
- **Receive:** detect and reconcile incoming digital dollar payments.
- **Track:** follow each payment until it is confirmed, so downstream systems act only on settled funds.

A useful comparison: just as a payment gateway let banks reach card networks without building card rails, this starter lets a Java platform reach blockchain rails without becoming a blockchain company.

## The Business Problem It Solves

Connecting a traditional banking system to a blockchain is normally months of specialist, high-risk engineering. Four problems cause most of the delay:

1. **Unreliable connections.** Blockchain networks experience outages and congestion. Payments must keep moving anyway.
2. **Unpredictable fees.** Network fees spike without warning and can quietly wipe out margins on small payments.
3. **Unclear settlement.** A payment that "looks sent" may never confirm. Systems that act too early create reconciliation errors.
4. **Key security.** Sending money requires cryptographic keys. Storing them in application code is an audit finding waiting to happen.

This starter packages solutions to all four into one tested, drop-in component. What typically takes months is reduced to **under five minutes of setup** for a team already using Spring Boot.

**Build it yourself vs. use this starter**

| | Build it in-house | Use this starter |
|---|---|---|
| **Time to first payment** | Months of specialist engineering | Under five minutes to add and configure |
| **Skills required** | Blockchain, cryptography, and key-management specialists | Your existing Java team |
| **Operational risk** | Discovered in production, after launch | Edge cases handled and tested up front |
| **Security review** | A new technology stack to assess | Integrates with your existing Spring security and vault setup |
| **Ongoing maintenance** | You track every chain and SDK change | One maintained component |

## Why This Matters to Your Organization

- **Speed becomes revenue.** A capability that would consume a quarter of engineering time can ship as a feature in a sprint. Earlier launch means earlier transaction volume.
- **Lower total cost of ownership.** You avoid specialized hires, bespoke infrastructure, and the long tail of blockchain maintenance—while keeping the team you already have productive.
- **Risk controls are built in, not bolted on.** Fee ceilings, settlement confirmations, and vault-based key storage are product features, not items on a future backlog. That shortens security and audit reviews.
- **It fits your governance.** The component runs inside the stack your institution already monitors, patches, and approves. No new platform, no new language, no separate operational silo.
- **No lock-in.** The same integration works across multiple blockchain networks (Base, Etherlink, Celo, Arbitrum, and Optimism), so a change in chain strategy is a configuration change—not a rebuild.
- **Staffing risk is low.** Java and Spring Boot skills are abundant in financial services, so the system can be maintained by the team you already employ and hire for.

## Why Java & Spring Boot Matter for Blockchain Adoption

The short version: this is built for the technology ecosystem your institution already trusts—not for the startup stack that most Web3 tools assume.

- **The enterprise standard.** [JetBrains' Developer Ecosystem Survey 2025](https://www.jetbrains.com/lp/devecosystem-2025/) (24,534 developers in 194 countries) and its [State of Java 2025](https://lp.jetbrains.com/the-state-of-java-2025/) companion report show Spring as the leading Java web framework at 65% usage, with Java 21 now at 40% regular adoption as the modern enterprise LTS baseline. *Why it matters:* your existing teams, tooling, hiring pipeline, and governance already cover this ground.
- **#1 microservices framework.** JRebel's (Perforce) Java Developer Productivity Report puts Spring Boot at 59% of Java microservices frameworks—more than 7x the runner-up (Quarkus, 8%). *Why it matters:* this is the architecture core banking engines, payment gateways, and corporate treasuries are already built on.
- **Proven at institutional scale.** 6sense tracks roughly 18,000 companies running Spring Boot in production, while [HG Insights](https://discovery.hginsights.com/product/spring-boot) tracks over 40,000—including JPMorgan Chase, Citi, Capital One, Mastercard, and American Express. *Why it matters:* you are joining a well-trodden path, not a pilot.
- **Financial services is Java's #2 vertical.** In [Azul's 2025 State of Java Survey & Report](https://www.azul.com/state-of-java-2025/) (2,039 Java professionals on six continents), financial services is the second-largest industry segment at 15% of respondents, behind only software (29%); Azul's customer base includes all 10 of the world's top 10 financial trading companies, plus Mastercard and Mizuho. *Why it matters:* this is not a consumer-web fad—it is the industry's operating standard.
- **Core banking already runs on Java.** [Atruvia AG](https://www.ibm.com/case-studies/atruvia-ag)—the banking-as-a-service provider behind 800+ German cooperative banks and 81 million accounts—has Java-enabled 85% of its core banking transactions, about 400 million Java transactions a day at peaks of 12,000 per second. [Celent's core banking assessments](https://www.fisglobal.com/-/media/fisglobal/files/pdf/report/retail-banking-core-banking-systems-na-large-bank-edition-2023-fis-reprint.pdf) likewise show modern platforms built predominantly on Java, with Spring Boot used even around COBOL cores. *Why it matters:* this stack already moves regulated, high-volume money today.
- **The talent exists.** Spring Boot is the skill employers prioritize most for Java roles (37%), per [hackajob's 2025 analysis](https://hackajob.com/en-us/talent/blog/java-developer-salaries-and-skills-in-2025), and [HackerRank](https://pages.hackerrank.com/blog/top-developer-skills-2025) measured a 75% year-over-year rise in Spring Boot assessment invites. In finance specifically, [eFinancialCareers](https://www.efinancialcareers.com/news/programming-languages-for-a-career-in-finance) reports 28% of finance technologists already have Java experience. *Why it matters:* supporting this system does not require a rare, expensive skill set.
- **The gap this fills.** Despite that footprint, almost all Web3 software kits target JavaScript and Node.js. Traditional institutions have had no idiomatic, production-hardened Spring Boot bridge for USDC settlement—until now. *Why it matters:* this is a genuine first-mover advantage, not another wrapper on an existing tool.

## Key Built-In Safeguards (In Plain English)

- **Automatic backup connections:** if a blockchain network connection degrades, the system switches to a backup so payments keep moving.
- **Spending guard for network fees:** before sending a batch, the system estimates the network fee and blocks the transaction if fees exceed your configured limit.
- **Automatic payment confirmation alerts:** your application is notified only after a payment is safely confirmed, so it never acts on incomplete transactions.
- **Bank-grade key security:** signing keys live in secure vaults or managed key services (AWS KMS, Google Cloud KMS, HashiCorp Vault) instead of inside the application.

## Designed to Fit, Not Replace

- **Your authentication stays yours.** The core starter deliberately does not impose Spring Security, so your existing OAuth2, mTLS, or API-gateway controls remain in charge of who can trigger payments.
- **Your keys stay in your vault.** Signing can be performed through your key-management service, so private keys need never be embedded in the application.
- **Your compliance stays your compliance.** Know-your-customer, anti-money-laundering, and custody decisions remain where they belong—with your institution.

## For Grant Reviewers: The Ecosystem Case

Grant programs exist to grow a chain's developer base and on-chain activity. Most funding understandably flows to JavaScript and TypeScript, because that is where most Web3 builders are. But the largest untouched pool of enterprise developers—and the institutions that move real payment volume—sit in Java, and until now they have had no first-class on-ramp. This project is that on-ramp.

**What a grant actually buys**

- **A reusable on-ramp, not a one-off integration.** Once the starter is in an institution's dependency list, every payment that institution sends settles on the chain—without it hiring a blockchain team or rewriting its stack.
- **The hard parts solved once, for everyone.** The failure modes that sink blockchain integrations are already handled and covered by an offline test suite: automatic failover between network endpoints (HTTP 503, 429, timeouts, 401), a gas-fee circuit breaker that blocks expensive batches, batch-size caps, gap-free transaction ordering so batched payments never collide, concurrent receipt confirmation, and a watcher for incoming payments. ([README](../README.md), [test suite](https://github.com/LMilfont/base-spring-boot-starter/tree/main/evm-spring-boot-autoconfigure/src/test))
- **A developer-acquisition funnel.** A sample REST API and a [companion dashboard](https://github.com/LMilfont/base-treasury-ui) take a Java developer from "curious" to a working payment flow in minutes—the shortest possible path to a first on-chain transaction.
- **A neutral public good.** Apache 2.0, no hosted service, no token, no paywall. No single vendor can tax or gate the on-ramp. ([LICENSE](../LICENSE))

**Why this is not a thin wrapper.** A wrapper exposes web3j and leaves the hard problems to the caller. This project owns them: resilient multi-endpoint connectivity, pre-flight cost protection, safe transaction ordering for batches, confirmation-aware eventing, and pluggable KMS/HSM signing that works without dragging cloud SDKs into the dependency tree. Those are the behaviors enterprises audit before they will move money.

**Why a chain should fund a chain-neutral tool.** The core stays neutral so one integration can serve every EVM chain—Base, Etherlink, Celo, Arbitrum, and Optimism. Chain-specific value belongs in optional extension modules, and the roadmap already names concrete ones: Celo CIP-64 fee abstraction, ERC-4337 paymasters for Base and Etherlink, and post-quantum signing aligned with Tezos X. A funding chain shapes the roadmap and gets first-class support without fragmenting the codebase or forcing institutions to choose sides.

**Delivery risk is low.** The maintainer has **five years as a Tezos Foundation grantee**, with delivered, maintained open-source projects across multiple grant cycles—[TezosJ](https://github.com/LMilfont/TezosJ) (Java SDK), [TezzeT](https://github.com/TezosRio/TezzeT) (desktop wallet), and [TAPS](https://github.com/LMilfont/taps) (production reward distribution). This repository ships with continuous integration, tagged releases via JitPack, documentation, and the tests referenced above.

**Honest scope.** This is not an audit, a custody service, or a compliance product. It is infrastructure that makes an institution's own security, custody, and compliance controls easier to apply—and saying so plainly is part of why it can be trusted.

## Due Diligence at a Glance

| Question a reviewer should ask | Short answer | Where to verify |
|---|---|---|
| Is this just a web3j wrapper? | No—it adds failover, fee protection, batch safety, confirmation tracking, and vault signing | [README](../README.md), test suite |
| Is it locked to one chain? | No—EVM-compatible; Base Sepolia by default, other chains by configuration | README compatibility section |
| Is the code open and reusable? | Apache 2.0, full source, no proprietary dependencies | [LICENSE](../LICENSE) |
| Does it build and pass tests? | CI runs on every change; offline suite plus an opt-in live testnet profile | CI badge, `mvn test`, `mvn -Ptestnet verify` |
| Is it maintained? | Versioned releases, documented roadmap, public issue tracker | Repository releases and roadmap |
| What if maintenance stops? | Small, conventional Spring code that any Java team can fork and own | Module layout in README |
| Who is behind it? | 25+ years in enterprise Java; five-year Tezos Foundation grantee | [About the Author](../README.md#about-the-author) |
| Can progress be verified? | Public commits, releases, and issues—no private reporting required | GitHub repository |

## Who Is It For?

- **Fintechs and payment gateways** that want to offer digital dollar payments without building blockchain plumbing in-house.
- **Corporate treasuries** that need batch payroll or supplier payouts with predictable controls and clear confirmation status.
- **Regulated financial institutions** that require strong security controls, audit-friendly behavior, and dependable operations when connecting to blockchain networks.

## See It Working

A companion visual dashboard is available here: https://github.com/LMilfont/base-treasury-ui

**Try it live (no local setup):** an interactive demo runs at https://base-treasury-ui.vercel.app/ — click through the treasury dashboard and test it directly in your browser. The demo is connected to Etherlink Shadownet; the free-tier Render backend may take ~30s to wake up on the first request.

The same starter works across multiple blockchain networks—**Base**, **Etherlink**, **Celo**, **Arbitrum**, and **Optimism**—so teams can reuse one integration as network strategy evolves, rather than funding a new project for every chain.

## Next Step

Add the dependency to an existing Spring Boot application and send a first payment in under five minutes. Setup instructions and a working sample are in the [project README](../README.md).

**For grant reviewers, a 15-minute evaluation path:**

```bash
mvn test                                    # offline suite: failover, fee guard, batch safety
mvn clean install
mvn -pl evm-spring-boot-sample spring-boot:run
curl "http://localhost:8080/balance"        # live read-only check against the default network
```
