# Base EVM Spring Boot Starter

[![Maven CI](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml/badge.svg?branch=main)](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml) [![JitPack](https://jitpack.io/v/LMilfont/base-spring-boot-starter.svg)](https://jitpack.io/#LMilfont/base-spring-boot-starter)

A clean, multi-module Maven project that provides a Spring Boot starter for EVM
chains. It targets **Base Sepolia** by default, runs on **Java 21+**, uses
**Spring Boot 3.4** and the **web3j 4.12.2** engine.

> **In plain English:** This open-source toolkit acts as a plug-and-play bridge that lets traditional banking and fintech systems send, batch-pay, and reconcile digital dollars (USDC) on modern blockchains in minutes—with built-in fee protection, automatic network failover, and bank-grade vault security.
> Read the full [Non-Technical Executive Overview](docs/OVERVIEW.md) to see what this project does and who it is built for.

What it adds on top of a plain web3j client:

- **RPC failover**: rotates through `web3.evm.rpc-urls` on timeouts, HTTP 408,
  429 and 5xx, and stays on the endpoint that answered.
- **Actuator health**: exposes chain id, latest block and the active RPC
  endpoint at `/actuator/health`.
- **USDC deposit events**: watches incoming `Transfer` logs on a virtual thread
  and publishes a Spring event once the transfer is confirmed.
- **Pluggable signing**: `EvmTransactionSigner` with a local private-key default
  and support for enterprise KMS/HSM signers without adding cloud SDKs.
- **Safe batch transfers**: `UsdcService.batchTransfer(...)` caps the batch size,
  blocks expensive batches with a pre-flight gas-fee circuit breaker, verifies
  the wallet can pay the gas, broadcasts with gap-free nonces, and confirms all
  receipts concurrently on Java 21 virtual threads.

## Modules

| Module                          | Description                                                                                                                                                                    |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `evm-spring-boot-autoconfigure` | `EvmProperties`, `EvmAutoConfiguration`, `EvmClient`, `UsdcService`, `UsdcTransferItem`, `BatchTransferResult`, `FailoverHttpService`, `EvmTransactionSigner`, `LocalPrivateKeyTransactionSigner`, `EvmHealthIndicator`, `UsdcDepositWatcher` and the auto-configuration imports file. |
| `base-spring-boot-starter`      | Empty starter that aggregates the auto-configuration module, web3j and Spring Boot. This is the only dependency applications need.                                             |
| `evm-spring-boot-sample`        | Executable REST API that prints a startup report, serves balance, transfer and batch-transfer endpoints and logs confirmed USDC deposits.                                     |

## Requirements

- JDK 21 or newer
- Maven 3.9+

The build pins a small JVM memory profile in `.mvn/jvm.config` and in the test
launchers so `mvn test` also runs on low-memory machines.

## Build

```bash
mvn clean verify
```

## Tests

```bash
mvn test
```

The default suite runs offline. It covers property defaults and binding,
auto-configuration, RPC failover (HTTP 503, 429, timeout, 401), the Actuator
health indicator, the deposit watcher and batch transfers. Batch tests use a
real local JSON-RPC HTTP server to verify the gas-fee circuit breaker, the batch
size limit, gap-free nonce sequencing and per-item receipt aggregation without
touching a network.

A read-only integration profile adds live Base Sepolia checks, including failover
from an unreachable endpoint to the public Base Sepolia RPC:

```bash
mvn -Ptestnet verify
```

## Configuration

All properties live under the `web3.evm` prefix and can be overridden with
environment variables through Spring Boot's relaxed binding.

| Property                          | Environment variable              | Default                                      |
| --------------------------------- | --------------------------------- | -------------------------------------------- |
| `web3.evm.network-name`           | `WEB3_EVM_NETWORK_NAME`           | `base-sepolia`                               |
| `web3.evm.chain-id`               | `WEB3_EVM_CHAIN_ID`               | `84532` (Base Sepolia)                       |
| `web3.evm.rpc-urls`               | `WEB3_EVM_RPC_URLS`               | `https://sepolia.base.org`                   |
| `web3.evm.rpc-timeout`            | `WEB3_EVM_RPC_TIMEOUT`            | `5s`                                         |
| `web3.evm.confirmations-required` | `WEB3_EVM_CONFIRMATIONS_REQUIRED` | `2`                                          |
| `web3.evm.usdc-contract-address`  | `WEB3_EVM_USDC_CONTRACT_ADDRESS`  | `0x036CbD53842c5426634e7929541eC2318f3dCF7e` |
| `web3.evm.builder-code`           | `WEB3_EVM_BUILDER_CODE`           | `bc_i6e6kxyz`                                |
| `web3.evm.wallet-private-key`     | `WEB3_EVM_WALLET_PRIVATE_KEY`     | none (read-only unless a custom signer)      |
| `web3.evm.deposits-enabled`       | `WEB3_EVM_DEPOSITS_ENABLED`       | `true`                                       |
| `web3.evm.deposit-poll-interval`  | `WEB3_EVM_DEPOSIT_POLL_INTERVAL`  | `5s`                                         |
| `web3.evm.deposit-watch-address`  | `WEB3_EVM_DEPOSIT_WATCH_ADDRESS`  | wallet address when configured               |
| `web3.evm.deposit-start-block`    | `WEB3_EVM_DEPOSIT_START_BLOCK`    | latest confirmed block at startup            |
| `web3.evm.max-batch-size`         | `WEB3_EVM_MAX_BATCH_SIZE`         | `50`                                         |
| `web3.evm.max-batch-gas-fee-eth`  | `WEB3_EVM_MAX_BATCH_GAS_FEE_ETH`  | `0.01` (`WEB3_EVM_MAX_BATCH_FEE_ETH` alias)  |

`rpc-urls` is a list. In YAML:

```yaml
web3:
  evm:
    rpc-urls:
      - https://sepolia.base.org
      - https://base-sepolia-rpc.publicnode.com
```

Or with an environment variable (comma separated):

```bash
export WEB3_EVM_RPC_URLS="https://sepolia.base.org,https://base-sepolia-rpc.publicnode.com"
```

Base Mainnet example (recommended public RPC list with eth_getLogs failover):

```bash
export WEB3_EVM_NETWORK_NAME=base-mainnet
export WEB3_EVM_CHAIN_ID=8453
export WEB3_EVM_RPC_URLS="https://base.drpc.org,https://rpc-base.blockmachine.io,https://1rpc.io,https://base-rpc.publicnode.com,https://mainnet.base.org"
export WEB3_EVM_USDC_CONTRACT_ADDRESS=0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913
```

`web3.evm.builder-code` is appended to USDC transfer calldata as an ERC-8021
attribution suffix (Base Builder Code). It defaults to `bc_i6e6kxyz`. Set it to
an empty value (`WEB3_EVM_BUILDER_CODE=`) to disable attribution and send
unmodified calldata.

`web3.evm.max-batch-fee-eth` (`WEB3_EVM_MAX_BATCH_FEE_ETH`) is a short alias for
`web3.evm.max-batch-gas-fee-eth`. The canonical property wins when both are set.

The auto-configuration can be switched off entirely with
`web3.evm.enabled=false` (`WEB3_EVM_ENABLED=false`).

## Beans

The starter registers the following beans, all with `@ConditionalOnMissingBean`
so they can be replaced:

- `FailoverHttpService` (`evmHttpService`): ordered JSON-RPC endpoints with
  timeout and HTTP-status failover
- `Web3j` (`evmWeb3j`): web3j client backed by the failover service
- `Credentials` (`evmCredentials`), only when a wallet private key is configured
- `EvmTransactionSigner` (`evmTransactionSigner`), only when a wallet private key
  is configured; defaults to `LocalPrivateKeyTransactionSigner` and backs off
  when the application defines its own signer
- `EvmClient` (`evmClient`): chain id, block number, balances, nonce, gas price
  and confirmation-aware receipt waiting
- `UsdcService` (`usdcService`): USDC balance queries, single transfers, safe
  batch transfers and batch gas-fee estimation
- `UsdcDepositWatcher` (`usdcDepositWatcher`): incoming USDC deposit watcher,
  enabled by default with `web3.evm.deposits-enabled=true`
- `EvmHealthIndicator` (`evmHealthIndicator`), only when Actuator is on the
  classpath

## Custom Signers: AWS KMS, GCP KMS & HashiCorp Vault

`UsdcService` signs through the `EvmTransactionSigner` bean, so the private key
never has to live in the application. When `web3.evm.wallet-private-key` is set,
the starter registers a `LocalPrivateKeyTransactionSigner`. Define your own
`EvmTransactionSigner` bean to sign with AWS KMS, Google Cloud KMS, HashiCorp
Vault Transit or an HSM; the default backs off cleanly and no cloud SDK is added
to the starter:

```java
@Configuration
class KmsSignerConfiguration {

    @Bean
    EvmTransactionSigner evmTransactionSigner(KmsClient kms) {
        return new KmsTransactionSigner(kms);
    }
}

final class KmsTransactionSigner implements EvmTransactionSigner {

    @Override
    public String getAddress() {
        return "0x..."; // derived from the KMS/HSM public key
    }

    @Override
    public String signTransaction(EvmTransactionRequest transaction) {
        // Build the legacy or EIP-1559 payload from the request and hash it.
        byte[] signature = kms.sign(unsignedPayloadHash(transaction));
        return encodeSignedTransaction(transaction, signature);
    }
}
```

The signer address is also used by the USDC deposit watcher and reported as
`signerAddress` by Actuator health. Override
`sendTransaction(Web3j, EvmTransactionRequest)` when broadcasting must also go
through the custody provider instead of the configured RPC endpoints.

## RPC failover

The client starts with the first entry of `web3.evm.rpc-urls`. A request that
times out (per `web3.evm.rpc-timeout`), receives HTTP 408, 429 or 5xx, or gets a
provider-limit JSON-RPC error on `eth_getLogs` (for example block-range or
result-size limits) moves to the next endpoint. The first endpoint that answers
becomes the current one, so subsequent requests keep using it. Other HTTP or
JSON-RPC errors, such as 401 or 404, fail immediately because they usually
indicate a configuration problem that affects every endpoint.

With Actuator on the classpath, `GET /actuator/health` reports the network, chain
id, latest block, active `rpcUrl`, number of configured endpoints and, when a
signer is available, its `signerAddress`.

## USDC deposit events

When a wallet private key, an `EvmTransactionSigner` bean or
`web3.evm.deposit-watch-address` is configured, the starter scans USDC `Transfer`
logs for incoming transfers to that address using
`eth_getLogs`. A `UsdcDepositConfirmedEvent` is published only after the transfer
reaches `web3.evm.confirmations-required` confirmations:

```java
@Component
class TreasuryDepositListener {

    private static final Logger log = LoggerFactory.getLogger(TreasuryDepositListener.class);

    @EventListener
    void onDeposit(UsdcDepositConfirmedEvent event) {
        log.info("Received {} USDC from {} in {} (block {})",
                event.amount().toPlainString(), event.from(), event.transactionHash(), event.blockNumber());
    }
}
```

The watcher runs on its own virtual thread, polls every
`web3.evm.deposit-poll-interval` and keeps recently delivered log keys in memory
to avoid duplicates. It starts at `web3.evm.deposit-start-block` when set,
otherwise at the latest block that can already have the required confirmations,
so a restart does not replay the whole chain. Event listeners run synchronously
on the watcher virtual thread.

## Safe batch USDC transfers

`UsdcService.batchTransfer(List<UsdcTransferItem>)` sends several USDC transfers
while enforcing production guardrails before anything is signed or broadcast:

- `web3.evm.max-batch-size` (default `50`) caps how many items one call accepts.
- `web3.evm.max-batch-gas-fee-eth` (default `0.01`) is a pre-flight circuit
  breaker. The estimated total fee (`currentGasPrice * gasLimit * transferCount`)
  is compared with this limit. On an L1 with expensive gas, a large batch fails
  immediately with an `EvmException` that shows the estimated fee and the
  configured maximum, instead of burning funds.
- The sender native balance must cover the estimated total gas fee.
- The pending nonce is fetched once and incremented locally for every item, so
  transactions are broadcast with a gap-free nonce sequence even when an RPC
  endpoint is rate limited.
- Each transaction carries the configured ERC-8021 builder-code suffix, and all
  receipts are awaited concurrently on Java 21 virtual threads. Every item
  returns a `BatchTransferResult` with its hash, receipt, success flag and any
  error.

Use `estimateBatchGasFeeEth(int transferCount)` to preview the fee that the
circuit breaker will check:

```java
List<BatchTransferResult> results = usdc.batchTransfer(List.of(
        new UsdcTransferItem("0x1111111111111111111111111111111111111111", new BigDecimal("0.50")),
        new UsdcTransferItem("0x2222222222222222222222222222222222222222", new BigDecimal("1.25"))));

BigDecimal estimatedFee = usdc.estimateBatchGasFeeEth(results.size());
boolean allConfirmed = results.stream().allMatch(BatchTransferResult::isSuccess);
```

## Compatibility with Other EVM Chains (Etherlink, Celo, Arbitrum, Optimism)

The starter is EVM-chain agnostic. The same artifact works on other EVM networks;
only the four properties below change (or their environment-variable
equivalents). RPC failover, Actuator health and deposit events keep working.

Etherlink mainnet:

```yaml
web3.evm.network-name: etherlink
web3.evm.chain-id: 42793
web3.evm.rpc-urls: https://node.mainnet.etherlink.com
web3.evm.usdc-contract-address: 0x796Ea11Fa2dD751eD01b53C372fFDB4AAa8f00F9
```

Celo mainnet:

```yaml
web3.evm.network-name: celo
web3.evm.chain-id: 42220
web3.evm.rpc-urls: https://celo.org
web3.evm.usdc-contract-address: 0xcebA9300f2b948710d2653dD7B07f33A8B32118C
```

Arbitrum One:

```yaml
web3.evm.network-name: arbitrum-one
web3.evm.chain-id: 42161
web3.evm.rpc-urls: https://arb1.arbitrum.io/rpc
web3.evm.usdc-contract-address: 0xaf88d065e77c8cC2239327C5EDb3A432268e5831
```

Optimism:

```yaml
web3.evm.network-name: optimism
web3.evm.chain-id: 10
web3.evm.rpc-urls: https://mainnet.optimism.io
web3.evm.usdc-contract-address: 0x0b2C639c533813f4Aa9D7837CAf62653d097Ff85
```

The chain id and USDC `decimals` (6) for these four mainnet contracts were
verified on-chain. Always re-check the USDC address on the target network before
moving funds.

## Usage

Add the starter to an application. The `v1.3.1` release is available through
[JitPack](https://jitpack.io) while Maven Central coordinates are not published:

```xml
<repositories>
    <repository>
        <id>jitpack.io</id>
        <url>https://jitpack.io</url>
    </repository>
</repositories>

<dependency>
    <groupId>com.github.LMilfont.base-spring-boot-starter</groupId>
    <artifactId>base-spring-boot-starter</artifactId>
    <version>v1.3.1</version>
</dependency>
```

Then inject the services:

```java
@Service
class TreasuryService {

    private final UsdcService usdc;

    private final EvmClient evm;

    TreasuryService(UsdcService usdc, EvmClient evm) {
        this.usdc = usdc;
        this.evm = evm;
    }

    BigDecimal balanceOf(String address) {
        this.evm.verifyChainId();
        return this.usdc.formattedBalanceOf(address);
    }

    TransactionReceipt pay(String recipient, BigDecimal amount) {
        return this.usdc.transfer(recipient, amount);
    }
}
```

## Run the sample

A live public demo (connected to Etherlink Shadownet) is running at **[https://base-treasury-ui.vercel.app/](https://base-treasury-ui.vercel.app/)** — source code available at https://github.com/LMilfont/base-treasury-ui *(note: the free-tier Render backend may take ~30s to wake up on the first request)*.

![Enterprise USDC Treasury UI](https://raw.githubusercontent.com/LMilfont/base-treasury-ui/main/docs/images/etherlink-dashboard.png)

Build and install the modules, then run the sample module:

```bash
mvn clean install
mvn -pl evm-spring-boot-sample spring-boot:run
```

The sample starts an HTTP API on port `8080` (override with `PORT` or
`SERVER_PORT`) and keeps running:

```bash
# Native and USDC balance of an arbitrary address (read-only)
curl "http://localhost:8080/balance?address=0x0000000000000000000000000000000000000000"

# Balance on one of the configured chain presets (see app.chains.*)
curl "http://localhost:8080/balance?address=0x0000000000000000000000000000000000000000&chainId=127823"

# Balance of the configured wallet
curl "http://localhost:8080/balance"

# Send USDC from the configured wallet
curl -X POST "http://localhost:8080/transfer" \
  -H "Content-Type: application/json" \
  -d '{"to":"0x0000000000000000000000000000000000000000","amount":0.5,"chainId":84532}'

# Send a safe batch on a selected chain (gas circuit breaker and nonce guards apply)
curl -X POST "http://localhost:8080/transfer/batch" \
  -H "Content-Type: application/json" \
  -d '{"chainId":11142220,"transfers":[{"to":"0x1111111111111111111111111111111111111111","amount":0.5},{"to":"0x2222222222222222222222222222222222222222","amount":1.25}]}'

# Actuator health
curl "http://localhost:8080/actuator/health"
```

`chainId` is optional in balance queries and transfer payloads. When it is
omitted or equals `web3.evm.chain-id`, the default auto-configured network is
used. Any other value must match a preset under `app.chains`; unknown chain ids
return HTTP `400 Bad Request`. RPC URLs and USDC contract addresses always come
from server-side configuration, so clients cannot supply arbitrary endpoints.
The sample ships with these presets:

| Chain id    | Network            | USDC contract address                        |
| ----------- | ------------------ | -------------------------------------------- |
| `127823`    | Etherlink Shadownet | `0x5c1477b40b4a2B00feC4da7758173A68B3A0eda8` |
| `84532`     | Base Sepolia        | `0x036CbD53842c5426634e7929541eC2318f3dCF7e` |
| `11142220`  | Celo Sepolia        | `0x01C5C0122039549AD1493B8220cABEdD739BC44E` |

Each preset also configures `network-name`, `rpc-urls`, and `builder-code` in
`evm-spring-boot-sample/src/main/resources/application.yml`. Transfers on a
non-default chain are signed with the same wallet / `EvmTransactionSigner` as
the default network.

The sample also exposes interactive API documentation through Springdoc OpenAPI
(added only to the sample module):

- Swagger UI: http://localhost:8080/swagger-ui.html
- OpenAPI spec: http://localhost:8080/v3/api-docs

Without a wallet the API is read-only: `GET /balance?address=...` works,
`GET /balance`, `POST /transfer` and `POST /transfer/batch` return `409`, and
deposit watching stays idle. To enable signing and deposit events:

```bash
export WEB3_EVM_WALLET_PRIVATE_KEY=0x...
mvn -pl evm-spring-boot-sample spring-boot:run
```

Every confirmed USDC deposit to the wallet is logged by the sample listener.

You can also run the packaged jar:

```bash
mvn clean package
java -jar evm-spring-boot-sample/target/evm-spring-boot-sample-1.3.1.jar
```

### Deploy the sample

A multi-stage `Dockerfile` at the repository root builds the sample with Maven
and runs it on a small JRE image tuned for 512 MB instances (Koyeb free tier or
Cloud Run). Both platforms inject `PORT`; the container reads it automatically.

```bash
docker build -t evm-spring-boot-sample .
docker run --rm -p 8080:8080 \
  -e WEB3_EVM_WALLET_PRIVATE_KEY=0x... \
  -e APP_DEMO_MAX_TRANSFER_AMOUNT=1.5 \
  -e APP_CORS_ALLOWED_ORIGINS=https://your-frontend.vercel.app \
  evm-spring-boot-sample
```

Two sample-only settings make a public demo safer:

| Property                     | Environment variable            | Default |
| ---------------------------- | ------------------------------- | ------- |
| `app.cors.allowed-origins`   | `APP_CORS_ALLOWED_ORIGINS`      | `*`     |
| `app.demo.max-transfer-amount` | `APP_DEMO_MAX_TRANSFER_AMOUNT` | `0`     |

`app.cors.allowed-origins` accepts a comma-separated list and is applied to every
REST endpoint globally. `app.demo.max-transfer-amount` caps each single transfer
and each batch item; amounts above the cap return HTTP `400 Bad Request`, and `0`
keeps transfers unlimited.

## Security notes

- `EvmProperties.toString()` redacts the wallet private key.
- Prefer a secret manager or environment variables over committing a key.
- Sending transactions verifies the node chain id against
  `web3.evm.chain-id` before broadcasting.
- Batch transfers enforce `max-batch-size`, `max-batch-gas-fee-eth` and the
  sender gas balance before any transaction is signed.
- Protect HTTP endpoints in production: the core starter intentionally avoids
  imposing `spring-boot-starter-security` so applications keep full control over
  their own auth stack. When exposing REST endpoints like `POST /transfer` and
  `POST /transfer/batch` (as in `evm-spring-boot-sample`), always secure them
  behind Spring Security (OAuth2 Resource Server / JWT scopes), mTLS, or a private
  API Gateway—never expose an unauthenticated signing endpoint to the public
  internet.

## Roadmap (Planned Extensions)

Upcoming optional extension modules, designed to stay outside the core starter:

- **Base Commerce Payments Protocol & B20 Memo Support:** Idiomatic Spring Boot wrappers for Base's `AuthCaptureEscrow` lifecycle (`charge`, `authorize`, `capture`, `void`, and `refund` with server-side `paymentInfoHash` event verification) alongside `B20` `transferWithMemo` reconciliation—allowing Java commerce backends to run escrow-backed checkouts and order-referenced payouts without writing Solidity.
- **ERC-4337 Paymasters (Base & Etherlink):** Native ERC-4337 Paymaster adapter support in `EvmTransactionSigner` for Base and Etherlink.
- **Celo CIP-64 Fee Abstraction (`feeCurrencyAdapters`):** Support gas payments directly in USDC/USDT by maintaining a separate `feeCurrency` adapter registry (18-decimal adapter contract addresses decoupled from 6-decimal ERC-20 token addresses) and dynamically resolving allowed adapters from Celo's on-chain `FeeCurrencyDirectory` rather than hardcoding them.
- **Idempotent Raw-Tx Replay Across Batch Failover:** Persist raw signed transaction bytes per `(chainId, sender, nonce)` across batch retry/reconciliation paths so ambiguous RPC send timeouts replay the exact signed payload rather than re-signing a competing nonce.
- **LATAM Fiat-to-Stablecoin Settlement Hooks (`PixProvider` SPI):** Pluggable `@ConditionalOnMissingBean` settlement orchestration connecting Brazilian instant payment rails (PIX / BR Code & PSP webhooks) to automated USDC / BRLm on-chain settlement with idempotency guards and gas circuit breakers.
- **Native MCP Treasury Server (`spring-ai-starter-mcp-server`):** Optional module exposing policy-guarded USDC payout, batch disbursement, and pre-flight gas quote MCP Tools over Streamable HTTP/SSE (with Bearer/OAuth2 protection), enabling enterprise AI agents (Claude Desktop, Claude Code, OpenCode, or remote workflows) to plug into EVM treasury rails under strict spend caps and recipient allowlists.
- **Read-Only MCP Resources for Treasury State (`treasury://...`):** Clean separation between passive context inspection and fund execution by exposing real-time native/USDC balances, remaining daily spend caps, active gas ceilings, RPC health status, and transaction ledgers as URI-addressable MCP Resources.
- **Agentic Audit Trail & Compliance Logs:** Intercept every agent-initiated `tool_use` invocation to persist structured payout rationales, originating request context, pre-flight policy/Safe-Roles validation outcomes, optional ERP approval hashes, and final on-chain settlement hashes—feeding directly into downstream evals and accounting exports (PDF/CSV/OFX).
- **Post-Quantum Transaction Signing (ML-DSA-44 / ERC-4337):** Pluggable `EvmTransactionSigner` module supporting NIST FIPS 204 (ML-DSA-44) post-quantum signatures via ERC-4337 Smart Accounts across all EVM chains (Base, Etherlink, Celo, Avalanche), aligned with Tezos X / Etherlink quantum-ready standards.
- **Enterprise Treasury Payout Workflows (Simulation Mode, Revenue Splits & Audit Exports):** Proven treasury payout patterns inspired by the author's production reward distribution system (TAPS): dry-run batch simulation (`dryRun`) for pre-execution ERP approval, proportional percentage-based revenue splitting (`distributeByShares` with exact 6-decimal USDC rounding), direct `.csv` batch ingestion, and exportable CSV/PDF audit receipts in the companion UI.
- **Scheduled & Recurring Treasury Payouts (@Scheduled / CRON Autopay):** Automated date/time and CRON-driven recurring USDC batch payouts (inspired by TAPS Autopay) with persistent idempotency guards to prevent duplicate runs across restarts, pre-flight balance and gas circuit-breaker checks, and execution webhooks/alerts.
- **Audit-Grade PDF, CSV & OFX Financial Statements (ERP & Accounting Reconciliation):** Automated generation of per-batch receipts and custom date-range statements in PDF (for human audit and compliance), CSV, and OFX (Open Financial Exchange)—enabling corporate ERPs and accounting software to automatically reconcile incoming USDC deposits and outgoing payouts just like a traditional bank account statement, complete with UTC timestamps, FITID transaction hashes, block numbers, and explorer verification links.

## About the Author

Created and maintained by **Luiz Milfont** ([GitHub](https://github.com/LMilfont) · [X/Twitter](https://x.com/luizmilfont)), a Senior Software Engineer with **25+ years of experience** designing enterprise Java/Spring Boot architectures and Web3 developer infrastructure.

- **5-Year Tezos Foundation Grantee:** Architected, delivered, and maintained production-grade open-source blockchain tooling across multiple grant cycles—including [TezosJ](https://github.com/LMilfont/TezosJ) (plain Java SDK), [TezzeT](https://github.com/TezosRio/TezzeT) (desktop wallet), and [TAPS](https://github.com/LMilfont/taps) (automated reward distribution system for block validators).

## License

Copyright 2026 Luiz Milfont.

Licensed under the [Apache License, Version 2.0](LICENSE).
