package com.example.evm.core;

import java.util.Objects;

import org.web3j.crypto.Credentials;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.TransactionEncoder;
import org.web3j.utils.Numeric;

/**
 * Default {@link EvmTransactionSigner} backed by an in-memory web3j
 * {@link Credentials} instance.
 *
 * <p>It is auto-configured only when {@code web3.evm.wallet-private-key} is set
 * and the application does not define another {@link EvmTransactionSigner}
 * bean. It signs both legacy and EIP-1559 transactions locally.
 */
public class LocalPrivateKeyTransactionSigner implements EvmTransactionSigner {

    private final Credentials credentials;

    public LocalPrivateKeyTransactionSigner(Credentials credentials) {
        this.credentials = Objects.requireNonNull(credentials, "credentials must not be null");
    }

    @Override
    public String getAddress() {
        return this.credentials.getAddress();
    }

    @Override
    public String signTransaction(EvmTransactionRequest transaction) {
        Objects.requireNonNull(transaction, "transaction must not be null");
        RawTransaction rawTransaction = transaction.isEip1559()
                ? RawTransaction.createTransaction(transaction.chainId(), transaction.nonce(),
                        transaction.gasLimit(), transaction.to(), transaction.value(), transaction.data(),
                        transaction.maxPriorityFeePerGas(), transaction.maxFeePerGas())
                : RawTransaction.createTransaction(transaction.nonce(), transaction.gasPrice(),
                        transaction.gasLimit(), transaction.to(), transaction.value(), transaction.data());
        return Numeric.toHexString(
                TransactionEncoder.signMessage(rawTransaction, transaction.chainId(), this.credentials));
    }
}
