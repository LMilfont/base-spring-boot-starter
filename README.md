# Base EVM Spring Boot Starter

[![Maven CI](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml/badge.svg?branch=main)](https://github.com/LMilfont/base-spring-boot-starter/actions/workflows/maven.yml)

A clean, multi-module Maven project that provides a Spring Boot starter for EVM
chains. It targets **Base Sepolia** by default, runs on **Java 21+**, uses
**Spring Boot 3.4** and the **web3j 4.12.2** engine.

## Modules

| Module                          | Description                                                                                                                        |
| ------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------- |
| `evm-spring-boot-autoconfigure` | `EvmProperties`, `EvmAutoConfiguration`, `EvmClient`, `UsdcService` and the auto-configuration imports file.                       |
| `base-spring-boot-starter`      | Empty starter that aggregates the auto-configuration module, web3j and Spring Boot. This is the only dependency applications need. |
| `evm-spring-boot-sample`        | Executable sample application that prints network, block and USDC wallet information.                                              |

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

The default suite runs offline and covers property defaults, relaxed binding and
the auto-configuration context. A read-only integration test against the live
Base Sepolia network can be run explicitly (requires internet access):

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
| `web3.evm.confirmations-required` | `WEB3_EVM_CONFIRMATIONS_REQUIRED` | `2`                                          |
| `web3.evm.usdc-contract-address`  | `WEB3_EVM_USDC_CONTRACT_ADDRESS`  | `0x036CbD53842c5426634e7929541eC2318f3dCF7e` |
| `web3.evm.wallet-private-key`     | `WEB3_EVM_WALLET_PRIVATE_KEY`     | none (read-only mode)                        |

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

The auto-configuration can be switched off entirely with
`web3.evm.enabled=false` (`WEB3_EVM_ENABLED=false`).

## Beans

The starter registers the following beans, all with `@ConditionalOnMissingBean`
so they can be replaced:

- `Web3j` (`evmWeb3j`) connected to the first configured RPC URL
- `Credentials` (`evmCredentials`), only when a wallet private key is configured
- `EvmClient` (`evmClient`): chain id, block number, balances, nonce, gas price
  and confirmation-aware receipt waiting
- `UsdcService` (`usdcService`): USDC balance queries and transfers

## Usage

Add the starter to an application:

```xml
<dependency>
    <groupId>io.github.lmilfont</groupId>
    <artifactId>base-spring-boot-starter</artifactId>
    <version>1.0.0-SNAPSHOT</version>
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

The application exits after printing a report. Without a wallet it only shows
the configured network and chain status. To query a balance:

```bash
export WEB3_EVM_WALLET_PRIVATE_KEY=0x...
mvn -pl evm-spring-boot-sample spring-boot:run
```

You can also run the packaged jar:

```bash
mvn clean package
java -jar evm-spring-boot-sample/target/evm-spring-boot-sample-1.0.0-SNAPSHOT.jar
```

## Security notes

- `EvmProperties.toString()` redacts the wallet private key.
- Prefer a secret manager or environment variables over committing a key.
- Sending transactions verifies the node chain id against
  `web3.evm.chain-id` before broadcasting.

## License

Copyright 2026 Luiz Milfont.

Licensed under the [Apache License, Version 2.0](LICENSE).
