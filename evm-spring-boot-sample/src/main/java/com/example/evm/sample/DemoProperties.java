package com.example.evm.sample;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Guardrails for the public demo deployment.
 *
 * <p>The sample can be exposed on a public testnet so that a frontend can call
 * it. To keep a single visitor from draining the demo wallet, the optional
 * {@code app.demo.max-transfer-amount} cap rejects any single transfer or batch
 * item above the configured USDC amount.
 */
@ConfigurationProperties(prefix = "app.demo")
public class DemoProperties {

    /**
     * Maximum USDC amount accepted per transfer or per batch item. Zero or a
     * negative value disables the cap and keeps transfers unlimited.
     * Environment variable: APP_DEMO_MAX_TRANSFER_AMOUNT.
     */
    private BigDecimal maxTransferAmount = BigDecimal.ZERO;

    public BigDecimal getMaxTransferAmount() {
        return this.maxTransferAmount;
    }

    public void setMaxTransferAmount(BigDecimal maxTransferAmount) {
        this.maxTransferAmount = maxTransferAmount;
    }

    /**
     * Whether a positive per-transfer cap is configured.
     */
    public boolean isTransferCapEnabled() {
        return this.maxTransferAmount != null && this.maxTransferAmount.signum() > 0;
    }
}
