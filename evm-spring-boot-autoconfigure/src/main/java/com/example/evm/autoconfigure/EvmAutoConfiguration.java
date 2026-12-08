package com.example.evm.autoconfigure;

import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.FailoverHttpService;
import com.example.evm.core.LocalPrivateKeyTransactionSigner;
import com.example.evm.core.UsdcDepositWatcher;
import com.example.evm.core.UsdcService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.util.StringUtils;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;

/**
 * Auto-configures a web3j {@link Web3j} client with RPC failover, optional
 * wallet {@link Credentials}, a pluggable {@link EvmTransactionSigner},
 * {@link EvmClient}, {@link UsdcService} and the {@link UsdcDepositWatcher}.
 *
 * <p>The configuration is active by default and can be switched off with
 * {@code web3.evm.enabled=false}.
 */
@AutoConfiguration
@ConditionalOnClass(Web3j.class)
@ConditionalOnProperty(prefix = "web3.evm", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(EvmProperties.class)
public class EvmAutoConfiguration {

    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public FailoverHttpService evmHttpService(EvmProperties properties) {
        return new FailoverHttpService(properties.getRpcUrls(), properties.getRpcTimeout());
    }

    @Bean
    @ConditionalOnMissingBean
    public Web3j evmWeb3j(FailoverHttpService evmHttpService) {
        return Web3j.build(evmHttpService);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "web3.evm", name = "wallet-private-key")
    public Credentials evmCredentials(EvmProperties properties) {
        String privateKey = properties.getWalletPrivateKey();
        if (!StringUtils.hasText(privateKey)) {
            throw new IllegalStateException(
                    "'web3.evm.wallet-private-key' is set but blank. Provide a 32-byte hex private key or remove the property.");
        }
        return Credentials.create(normalizePrivateKey(privateKey));
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "web3.evm", name = "wallet-private-key")
    public EvmTransactionSigner evmTransactionSigner(Credentials credentials) {
        return new LocalPrivateKeyTransactionSigner(credentials);
    }

    @Bean
    @ConditionalOnMissingBean
    public EvmClient evmClient(Web3j web3j, EvmProperties properties) {
        return new EvmClient(web3j, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public UsdcService usdcService(Web3j web3j, EvmClient evmClient, EvmProperties properties,
            ObjectProvider<EvmTransactionSigner> signer, ObjectProvider<Credentials> credentials) {
        return new UsdcService(web3j, evmClient, properties, resolveSigner(signer, credentials));
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "web3.evm", name = "deposits-enabled", havingValue = "true",
            matchIfMissing = true)
    public UsdcDepositWatcher usdcDepositWatcher(Web3j web3j, EvmClient evmClient, UsdcService usdcService,
            EvmProperties properties, ApplicationEventPublisher eventPublisher,
            ObjectProvider<EvmTransactionSigner> signer, ObjectProvider<Credentials> credentials) {
        return new UsdcDepositWatcher(web3j, evmClient, usdcService, properties, eventPublisher,
                resolveSigner(signer, credentials));
    }

    static EvmTransactionSigner resolveSigner(ObjectProvider<EvmTransactionSigner> signer,
            ObjectProvider<Credentials> credentials) {
        EvmTransactionSigner availableSigner = signer.getIfAvailable();
        if (availableSigner != null) {
            return availableSigner;
        }
        Credentials legacyCredentials = credentials.getIfAvailable();
        return (legacyCredentials != null) ? new LocalPrivateKeyTransactionSigner(legacyCredentials) : null;
    }

    private static String normalizePrivateKey(String privateKey) {
        String key = privateKey.trim();
        if (key.startsWith("0x") || key.startsWith("0X")) {
            key = key.substring(2);
        }
        if (key.length() != 64 || !key.matches("[0-9a-fA-F]{64}")) {
            throw new IllegalStateException(
                    "'web3.evm.wallet-private-key' must be a 32-byte hex string (64 hex characters, optional 0x prefix)");
        }
        return key;
    }
}
