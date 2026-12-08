package com.example.evm.core;

import java.math.BigDecimal;

/**
 * One USDC transfer inside a {@link UsdcService#batchTransfer(java.util.List)}
 * call.
 *
 * @param recipient destination address
 * @param amount human-readable USDC amount, for example {@code 1.50}
 */
public record UsdcTransferItem(String recipient, BigDecimal amount) {

    /**
     * Alias for {@link #recipient()} matching the JSON field used by the sample
     * API.
     */
    public String to() {
        return recipient;
    }
}
