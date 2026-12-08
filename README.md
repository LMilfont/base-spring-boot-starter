# Base EVM Spring Boot Starter

[![Maven CI](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml/badge.svg?branch=main)](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml) [![JitPack](https://jitpack.io/v/LMilfont/base-spring-boot-starter.svg)](https://jitpack.io/#LMilfont/base-spring-boot-starter)

A clean, multi-module Maven project that provides a Spring Boot starter for EVM
chains. It targets **Base Sepolia** by default, runs on **Java 21+**, uses
**Spring Boot 3.4** and the **web3j 4.12.2** engine.

What it adds on top of a plain web3j client:

- **RPC failover**: rotates through `web3.evm.rpc-urls` on timeouts, HTTP 408,
  429 and 5xx, and stays on the endpoint that answered.
- **Actuator health**: exposes chain id, latest block and the active RPC
  endpoint at `/actuator/health`.
- **USDC deposit events**: watches incoming `Transfer` logs on a virtual thread
  and publishes a Spring event once the transfer is confirmed.
- **Pluggable signing**: `EvmTransactionSigner` with a local private-key default
  and support for enterprise KMS/HSM signers without adding cloud SDKs.

## Modules

| Module                          | Description                                                                                                                                                                    |
| ------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `evm-spring-boot-autoconfigure` | `EvmProperties`, `EvmAutoConfiguration`, `EvmClient`, `UsdcService`, `FailoverHttpService`, `EvmTransactionSigner`, `LocalPrivateKeyTransactionSigner`, `EvmHealthIndicator`, `UsdcDepositWatcher` and the auto-configuration imports file. |
| `base-spring-boot-starter`      | Empty starter that aggregates the auto-configuration module, web3j and Spring Boot. This is the only dependency applications need.                                             |
| `evm-spring-boot-sample`        | Executable REST API that prints a startup report, serves balance/transfer endpoints and logs confirmed USDC deposits.                                                          |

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
health indicator and the deposit watcher. Failover, health and deposit tests
use a real local JSON-RPC HTTP server instead of mocks.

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
- `UsdcService` (`usdcService`): USDC balance queries and transfers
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

## Compatibility with Other EVM Chains (Etherlink, Arbitrum, Optimism)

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

The chain id and USDC `decimals` (6) for these three mainnet contracts were
verified on-chain. Always re-check the USDC address on the target network before
moving funds.

## Usage

Add the starter to an application. The `v1.2.0` release is available through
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
    <version>v1.2.0</version>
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

Build and install the modules, then run the sample module:

```bash
mvn clean install
mvn -pl evm-spring-boot-sample spring-boot:run
```

The sample starts an HTTP API on port `8080` (override with `SERVER_PORT`) and
keeps running:

```bash
# Native and USDC balance of an arbitrary address (read-only)
curl "http://localhost:8080/balance?address=0x0000000000000000000000000000000000000000"

# Balance of the configured wallet
curl "http://localhost:8080/balance"

# Send USDC from the configured wallet
curl -X POST "http://localhost:8080/transfer" \
  -H "Content-Type: application/json" \
  -d '{"to":"0x0000000000000000000000000000000000000000","amount":0.5}'

# Actuator health
curl "http://localhost:8080/actuator/health"
```

Without a wallet the API is read-only: `GET /balance?address=...` works,
`GET /balance` and `POST /transfer` return `409`, and deposit watching stays
idle. To enable signing and deposit events:

```bash
export WEB3_EVM_WALLET_PRIVATE_KEY=0x...
mvn -pl evm-spring-boot-sample spring-boot:run
```

Every confirmed USDC deposit to the wallet is logged by the sample listener.

You can also run the packaged jar:

```bash
mvn clean package
java -jar evm-spring-boot-sample/target/evm-spring-boot-sample-1.2.0.jar
```

## Security notes

- `EvmProperties.toString()` redacts the wallet private key.
- Prefer a secret manager or environment variables over committing a key.
- Sending transactions verifies the node chain id against
  `web3.evm.chain-id` before broadcasting.

## About the Author

Created and maintained by **Luiz Milfont** ([GitHub](https://github.com/LMilfont) · [X/Twitter](https://x.com/luizmilfont)), a Senior Software Engineer with **25+ years of experience** designing enterprise Java/Spring Boot architectures and Web3 developer infrastructure.

- **5-Year Tezos Foundation Grantee:** Architected, delivered, and maintained production-grade open-source blockchain tooling across multiple grant cycles—including [TezosJ](https://github.com/LMilfont/TezosJ) (plain Java SDK), [TezzeT](https://github.com/TezosRio/TezzeT) (desktop wallet), and [TAPS](https://github.com/LMilfont/taps) (automated reward distribution system for block validators).

## License

Copyright 2026 Luiz Milfont.

Licensed under the [Apache License, Version 2.0](LICENSE).
