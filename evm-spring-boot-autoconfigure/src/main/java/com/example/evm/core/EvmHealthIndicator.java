package com.example.evm.core;

import com.example.evm.autoconfigure.EvmProperties;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;

/**
 * Actuator health indicator that checks the configured chain and RPC endpoint.
 *
 * <p>The indicator is registered only when Spring Boot Actuator is on the
 * classpath. A failing RPC call, a timeout on every endpoint or a chain id
 * mismatch reports {@code DOWN}.
 */
public class EvmHealthIndicator implements HealthIndicator {

    private final EvmClient evmClient;

    private final EvmProperties properties;

    private final FailoverHttpService httpService;

    public EvmHealthIndicator(EvmClient evmClient, EvmProperties properties, FailoverHttpService httpService) {
        this.evmClient = evmClient;
        this.properties = properties;
        this.httpService = httpService;
    }

    @Override
    public Health health() {
        try {
            this.evmClient.verifyChainId();
            Health.Builder builder = Health.up()
                    .withDetail("network", this.properties.getNetworkName())
                    .withDetail("chainId", this.properties.getChainId())
                    .withDetail("latestBlock", this.evmClient.latestBlockNumber());
            if (this.httpService != null) {
                builder.withDetail("rpcUrl", this.httpService.currentUrl())
                        .withDetail("rpcEndpoints", this.httpService.endpointCount());
            }
            return builder.build();
        }
        catch (RuntimeException ex) {
            return Health.down(ex)
                    .withDetail("network", this.properties.getNetworkName())
                    .withDetail("chainId", this.properties.getChainId())
                    .build();
        }
    }
}
