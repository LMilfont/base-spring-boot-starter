package com.example.evm.core;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Published after an incoming USDC transfer reaches the configured number of
 * confirmations.
 *
 * <p>The event is delivered synchronously on the virtual thread that runs the
 * deposit watcher, so listeners that block will delay the next scan.
 *
 * @param transactionHash hash of the transaction that emitted the Transfer log
 * @param from sender address
 * @param to recipient address
 * @param amount transfer amount scaled by {@link #decimals()}
 * @param amountRaw transfer amount in the smallest USDC unit
 * @param decimals number of decimals reported by the USDC contract
 * @param contractAddress USDC contract that emitted the event
 * @param blockNumber block that contains the transfer
 * @param confirmations confirmations observed when the event was published
 */
public record UsdcDepositConfirmedEvent(
        String transactionHash,
        String from,
        String to,
        BigDecimal amount,
        BigInteger amountRaw,
        int decimals,
        String contractAddress,
        BigInteger blockNumber,
        int confirmations) {
}
