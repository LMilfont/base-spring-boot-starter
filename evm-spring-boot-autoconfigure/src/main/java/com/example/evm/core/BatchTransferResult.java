package com.example.evm.core;

import java.math.BigDecimal;
import java.math.BigInteger;

import org.web3j.protocol.core.methods.response.TransactionReceipt;

/**
 * Outcome of one item in a {@link UsdcService#batchTransfer(java.util.List)}
 * call.
 *
 * <p>A result is returned for every input item. When the transaction was
 * broadcast, {@link #transactionHash()} and {@link #receipt()} are populated.
 * When signing, broadcasting or receipt confirmation failed, {@link #error()}
 * describes the failure and {@link #isSuccess()} returns {@code false}.
 *
 * @param transfer the original transfer item
 * @param transactionHash hash returned by the node, or {@code null} when the
 * transfer was not broadcast
 * @param receipt confirmed receipt, or {@code null} when confirmation failed
 * @param error failure description, or {@code null} on success
 */
public record BatchTransferResult(UsdcTransferItem transfer, String transactionHash,
        TransactionReceipt receipt, String error) {

    /**
     * Whether the transaction was mined successfully.
     */
    public boolean isSuccess() {
        return this.error == null && this.receipt != null && this.receipt.isStatusOK();
    }

    /**
     * Alias for {@link #isSuccess()}.
     */
    public boolean success() {
        return isSuccess();
    }

    /**
     * Receipt status ({@code 0x1} or {@code 0x0}), or {@code null} when the
     * transfer was not confirmed.
     */
    public String status() {
        return (this.receipt != null) ? this.receipt.getStatus() : null;
    }

    /**
     * Block number of the receipt, or {@code null} when the transfer was not
     * confirmed.
     */
    public BigInteger blockNumber() {
        return (this.receipt != null) ? this.receipt.getBlockNumber() : null;
    }

    /**
     * Destination address copied from the transfer item.
     */
    public String recipient() {
        return (this.transfer != null) ? this.transfer.recipient() : null;
    }

    /**
     * Alias for {@link #recipient()}.
     */
    public String to() {
        return recipient();
    }

    /**
     * Human-readable amount copied from the transfer item.
     */
    public BigDecimal amount() {
        return (this.transfer != null) ? this.transfer.amount() : null;
    }
}
