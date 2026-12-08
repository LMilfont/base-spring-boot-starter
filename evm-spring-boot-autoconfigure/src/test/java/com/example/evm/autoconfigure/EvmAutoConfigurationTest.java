package com.example.evm.autoconfigure;

import java.security.GeneralSecurityException;
import java.time.Duration;

import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmTransactionRequest;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.FailoverHttpService;
import com.example.evm.core.LocalPrivateKeyTransactionSigner;
import com.example.evm.core.UsdcDepositWatcher;
import com.example.evm.core.UsdcService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Keys;
import org.web3j.protocol.Web3j;
import org.web3j.utils.Numeric;

import static org.assertj.core.api.Assertions.assertThat;

class EvmAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(EvmAutoConfiguration.class));

    @Test
    void registersReadOnlyBeansByDefault() {
        this.contextRunner.run((context) -> {
            assertThat(context).hasSingleBean(EvmProperties.class);
            assertThat(context).hasSingleBean(Web3j.class);
            assertThat(context).hasSingleBean(FailoverHttpService.class);
            assertThat(context).hasSingleBean(EvmClient.class);
            assertThat(context).hasSingleBean(UsdcService.class);
            assertThat(context).hasSingleBean(UsdcDepositWatcher.class);
            assertThat(context).doesNotHaveBean(Credentials.class);
            assertThat(context).doesNotHaveBean(EvmTransactionSigner.class);
            assertThat(context.getBean(EvmProperties.class).getChainId()).isEqualTo(84532L);
        });
    }

    @Test
    void bindsPropertiesAndCreatesWalletCredentials() {
        String privateKey = generatePrivateKey();
        this.contextRunner
                .withPropertyValues(
                        "web3.evm.network-name=base-mainnet",
                        "web3.evm.chain-id=8453",
                        "web3.evm.rpc-urls=https://mainnet.base.org,https://base.llamarpc.com",
                        "web3.evm.rpc-timeout=3s",
                        "web3.evm.confirmations-required=5",
                        "web3.evm.max-batch-size=25",
                        "web3.evm.max-batch-gas-fee-eth=0.05",
                        "web3.evm.wallet-private-key=" + privateKey)
                .run((context) -> {
                    EvmProperties properties = context.getBean(EvmProperties.class);
                    assertThat(properties.getNetworkName()).isEqualTo("base-mainnet");
                    assertThat(properties.getChainId()).isEqualTo(8453L);
                    assertThat(properties.getRpcUrls())
                            .containsExactly("https://mainnet.base.org", "https://base.llamarpc.com");
                    assertThat(properties.getConfirmationsRequired()).isEqualTo(5);
                    assertThat(properties.getRpcTimeout()).isEqualTo(Duration.ofSeconds(3));
                    assertThat(properties.getMaxBatchSize()).isEqualTo(25);
                    assertThat(properties.getMaxBatchGasFeeEth()).isEqualByComparingTo("0.05");
                    assertThat(context).hasSingleBean(Credentials.class);
                    assertThat(context).hasSingleBean(EvmTransactionSigner.class);
                    assertThat(context.getBean(EvmTransactionSigner.class))
                            .isInstanceOf(LocalPrivateKeyTransactionSigner.class);
                    assertThat(context.getBean(EvmTransactionSigner.class).getAddress())
                            .isEqualTo(context.getBean(Credentials.class).getAddress())
                            .startsWith("0x");
                });
    }

    @Test
    void bindsTheShortBatchFeeAlias() {
        this.contextRunner
                .withPropertyValues("web3.evm.max-batch-fee-eth=0.02")
                .run((context) -> assertThat(context.getBean(EvmProperties.class).getMaxBatchGasFeeEth())
                        .isEqualByComparingTo("0.02"));
    }

    @Test
    void canonicalBatchFeeWinsOverTheShortAlias() {
        this.contextRunner
                .withPropertyValues("web3.evm.max-batch-fee-eth=0.02",
                        "web3.evm.max-batch-gas-fee-eth=0.03")
                .run((context) -> assertThat(context.getBean(EvmProperties.class).getMaxBatchGasFeeEth())
                        .isEqualByComparingTo("0.03"));
    }

    @Test
    void customSignerBeanOverridesTheLocalPrivateKeySigner() {
        String privateKey = generatePrivateKey();
        this.contextRunner
                .withPropertyValues("web3.evm.wallet-private-key=" + privateKey)
                .withUserConfiguration(CustomSignerConfiguration.class)
                .run((context) -> {
                    assertThat(context).hasSingleBean(EvmTransactionSigner.class);
                    EvmTransactionSigner signer = context.getBean(EvmTransactionSigner.class);
                    assertThat(signer).isInstanceOf(CustomSigner.class);
                    assertThat(signer.getAddress()).isEqualTo(CustomSigner.ADDRESS);
                    assertThat(context).hasSingleBean(UsdcService.class);
                });
    }

    @Test
    void adaptsALegacyCredentialsBeanWhenNoWalletKeyIsSet() throws GeneralSecurityException {
        Credentials credentials = Credentials.create(Keys.createEcKeyPair());
        StaticListableBeanFactory beanFactory = new StaticListableBeanFactory();
        beanFactory.addBean("credentials", credentials);

        EvmTransactionSigner signer = EvmAutoConfiguration.resolveSigner(
                beanFactory.getBeanProvider(EvmTransactionSigner.class),
                beanFactory.getBeanProvider(Credentials.class));

        assertThat(signer).isInstanceOf(LocalPrivateKeyTransactionSigner.class);
        assertThat(signer.getAddress()).isEqualTo(credentials.getAddress());
    }

    @Test
    void backsOffWhenDisabled() {
        this.contextRunner.withPropertyValues("web3.evm.enabled=false").run((context) -> {
            assertThat(context).doesNotHaveBean(Web3j.class);
            assertThat(context).doesNotHaveBean(FailoverHttpService.class);
            assertThat(context).doesNotHaveBean(EvmClient.class);
            assertThat(context).doesNotHaveBean(UsdcService.class);
            assertThat(context).doesNotHaveBean(UsdcDepositWatcher.class);
            assertThat(context).doesNotHaveBean(EvmTransactionSigner.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomSignerConfiguration {

        @Bean
        EvmTransactionSigner customSigner() {
            return new CustomSigner();
        }
    }

    static class CustomSigner implements EvmTransactionSigner {

        static final String ADDRESS = "0x1111111111111111111111111111111111111111";

        @Override
        public String getAddress() {
            return ADDRESS;
        }

        @Override
        public String signTransaction(EvmTransactionRequest transaction) {
            return "0x";
        }
    }

    private static String generatePrivateKey() {
        try {
            return Numeric.toHexStringWithPrefixZeroPadded(Keys.createEcKeyPair().getPrivateKey(), 64);
        }
        catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to generate a test key pair", ex);
        }
    }
}
