package com.example.evm.core;

import java.math.BigInteger;

import com.example.evm.autoconfigure.EvmAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Read-only integration test against the live Base Sepolia network.
 *
 * <p>Run with {@code mvn -Ptestnet verify}. The default {@code mvn test} build
 * does not execute this class because it requires internet access.
 */
class BaseSepoliaTestnetIT {

    private static final String ZERO_ADDRESS = "0x0000000000000000000000000000000000000000";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(EvmAutoConfiguration.class));

    @Test
    void readsChainStateAndUsdcContractFromBaseSepolia() {
        this.contextRunner.run((context) -> {
            EvmClient evm = context.getBean(EvmClient.class);
            UsdcService usdc = context.getBean(UsdcService.class);

            evm.verifyChainId();
            assertThat(evm.chainId()).isEqualTo(BigInteger.valueOf(84532L));
            assertThat(evm.latestBlockNumber()).isPositive();
            assertThat(evm.balanceWei(ZERO_ADDRESS)).isNotNegative();

            assertThat(usdc.contractAddress()).isEqualTo("0x036CbD53842c5426634e7929541eC2318f3dCF7e");
            assertThat(usdc.decimals()).isEqualTo(6);
            assertThat(usdc.balanceOf(ZERO_ADDRESS)).isNotNegative();
        });
    }

    @Test
    void failsOverFromAnUnreachableEndpointToBaseSepolia() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(EvmAutoConfiguration.class))
                .withPropertyValues(
                        "web3.evm.rpc-urls=http://127.0.0.1:1,https://sepolia.base.org",
                        "web3.evm.rpc-timeout=2s")
                .run((context) -> {
                    EvmClient evm = context.getBean(EvmClient.class);
                    FailoverHttpService service = context.getBean(FailoverHttpService.class);

                    evm.verifyChainId();
                    assertThat(evm.chainId()).isEqualTo(BigInteger.valueOf(84532L));
                    assertThat(service.currentUrl()).isEqualTo("https://sepolia.base.org");
                });
    }
}
