package com.example.evm.autoconfigure;

import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmHealthIndicator;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.FailoverHttpService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.web3j.crypto.Credentials;

/**
 * Registers the EVM health indicator when Spring Boot Actuator is available.
 */
@AutoConfiguration(after = EvmAutoConfiguration.class)
@ConditionalOnClass(HealthIndicator.class)
@ConditionalOnBean(EvmClient.class)
public class EvmHealthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(EvmHealthIndicator.class)
    public EvmHealthIndicator evmHealthIndicator(EvmClient evmClient, EvmProperties properties,
            ObjectProvider<FailoverHttpService> httpService, ObjectProvider<EvmTransactionSigner> signer,
            ObjectProvider<Credentials> credentials) {
        return new EvmHealthIndicator(evmClient, properties, httpService.getIfAvailable(),
                EvmAutoConfiguration.resolveSigner(signer, credentials));
    }
}
