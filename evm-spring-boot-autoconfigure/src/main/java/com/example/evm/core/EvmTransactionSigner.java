package com.example.evm.core;

import java.io.IOException;

import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.EthSendTransaction;

/**
 * Pluggable transaction signer used by {@link UsdcService} and the rest of the
 * starter.
 *
 * <p>The default implementation is
 * {@link LocalPrivateKeyTransactionSigner}, which is auto-configured when
 * {@code web3.evm.wallet-private-key} is set. Applications that keep keys in an
 * enterprise key manager can register their own {@link EvmTransactionSigner}
 * bean; the auto-configuration backs off and no private key is required.
 *
 * <p>Only {@link #getAddress()} and {@link #signTransaction(EvmTransactionRequest)}
 * must be implemented. The default {@link #sendTransaction(Web3j, EvmTransactionRequest)}
 * broadcasts the signed payload through web3j and can be overridden when
 * submission must also go through the key manager or a custody provider.
 */
public interface EvmTransactionSigner {

    /**
     * The address controlled by this signer.
     */
    String getAddress();

    /**
     * Signs a legacy or EIP-1559 transaction and returns the raw signed
     * transaction as a {@code 0x}-prefixed hex string.
     */
    String signTransaction(EvmTransactionRequest transaction);

    /**
     * Signs and submits the transaction through the given web3j client.
     * @return the submitted transaction hash
     */
    default String sendTransaction(Web3j web3j, EvmTransactionRequest transaction) {
        String signedTransaction = signTransaction(transaction);
        try {
            EthSendTransaction response = RpcSupport.requireSuccess(
                    web3j.ethSendRawTransaction(signedTransaction).send(), "submit transaction");
            return response.getTransactionHash();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to submit transaction", ex);
        }
    }
}
