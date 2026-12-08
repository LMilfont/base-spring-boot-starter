package com.example.evm.core;

import java.math.BigInteger;
import java.util.Objects;

/**
 * Immutable description of a legacy or EIP-1559 EVM transaction to be signed.
 *
 * <p>Use {@link #legacy(long, BigInteger, BigInteger, BigInteger, String, BigInteger, String)}
 * or {@link #eip1559(long, BigInteger, BigInteger, BigInteger, BigInteger, String, BigInteger, String)}
 * to build a request. The request is intentionally independent from the local
 * private-key signer so that enterprise signers (AWS KMS, Google Cloud KMS,
 * HashiCorp Vault, HSMs) can implement {@link EvmTransactionSigner} without
 * exposing a private key to the application.
 */
public record EvmTransactionRequest(
        long chainId,
        BigInteger nonce,
        BigInteger gasPrice,
        BigInteger maxPriorityFeePerGas,
        BigInteger maxFeePerGas,
        BigInteger gasLimit,
        String to,
        BigInteger value,
        String data) {

    public EvmTransactionRequest {
        Objects.requireNonNull(nonce, "nonce must not be null");
        Objects.requireNonNull(gasLimit, "gasLimit must not be null");
        Objects.requireNonNull(value, "value must not be null");
        data = (data != null) ? data : "0x";
        boolean eip1559 = (maxPriorityFeePerGas != null) || (maxFeePerGas != null);
        if (eip1559) {
            Objects.requireNonNull(maxPriorityFeePerGas,
                    "maxPriorityFeePerGas must not be null for EIP-1559 transactions");
            Objects.requireNonNull(maxFeePerGas, "maxFeePerGas must not be null for EIP-1559 transactions");
        }
        else {
            Objects.requireNonNull(gasPrice, "gasPrice must not be null for legacy transactions");
        }
    }

    /**
     * Creates a legacy (pre-EIP-1559) transaction request.
     */
    public static EvmTransactionRequest legacy(long chainId, BigInteger nonce, BigInteger gasPrice,
            BigInteger gasLimit, String to, BigInteger value, String data) {
        return new EvmTransactionRequest(chainId, nonce, gasPrice, null, null, gasLimit, to, value, data);
    }

    /**
     * Creates an EIP-1559 (type 2) transaction request.
     */
    public static EvmTransactionRequest eip1559(long chainId, BigInteger nonce,
            BigInteger maxPriorityFeePerGas, BigInteger maxFeePerGas, BigInteger gasLimit,
            String to, BigInteger value, String data) {
        return new EvmTransactionRequest(chainId, nonce, null, maxPriorityFeePerGas, maxFeePerGas,
                gasLimit, to, value, data);
    }

    /**
     * Whether this request carries EIP-1559 fee fields.
     */
    public boolean isEip1559() {
        return this.maxFeePerGas != null;
    }
}
