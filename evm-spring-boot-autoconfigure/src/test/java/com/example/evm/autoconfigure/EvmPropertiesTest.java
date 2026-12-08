package com.example.evm.autoconfigure;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EvmPropertiesTest {

    @Test
    void exposesBaseSepoliaDefaults() {
        EvmProperties properties = new EvmProperties();

        assertThat(properties.isEnabled()).isTrue();
        assertThat(properties.getNetworkName()).isEqualTo("base-sepolia");
        assertThat(properties.getChainId()).isEqualTo(84532L);
        assertThat(properties.getRpcUrls()).containsExactly("https://sepolia.base.org");
        assertThat(properties.getRpcTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getConfirmationsRequired()).isEqualTo(2);
        assertThat(properties.isDepositsEnabled()).isTrue();
        assertThat(properties.getDepositPollInterval()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getDepositWatchAddress()).isNull();
        assertThat(properties.getDepositStartBlock()).isNull();
        assertThat(properties.getUsdcContractAddress()).isEqualTo("0x036CbD53842c5426634e7929541eC2318f3dCF7e");
        assertThat(properties.getBuilderCode()).isEqualTo("bc_i6e6kxyz");
        assertThat(properties.getWalletPrivateKey()).isNull();
        assertThat(properties.getMaxBatchSize()).isEqualTo(50);
        assertThat(properties.getMaxBatchGasFeeEth()).isEqualByComparingTo("0.01");
    }

    @Test
    void redactsTheWalletPrivateKeyInToString() {
        EvmProperties properties = new EvmProperties();
        properties.setWalletPrivateKey("redacted-test-value");

        assertThat(properties.toString())
                .doesNotContain("redacted-test-value")
                .contains("walletPrivateKey=******");
    }
}
