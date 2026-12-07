package com.example.evm.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.Objects;

import com.example.evm.autoconfigure.EvmProperties;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.response.EthBlockNumber;
import org.web3j.protocol.core.methods.response.EthChainId;
import org.web3j.protocol.core.methods.response.EthGasPrice;
import org.web3j.protocol.core.methods.response.EthGetBalance;
import org.web3j.protocol.core.methods.response.EthGetTransactionCount;
import org.web3j.protocol.core.methods.response.EthGetTransactionReceipt;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.utils.Convert;
import org.web3j.utils.Convert.Unit;

/**
 * Synchronous, exception-friendly facade over a web3j {@link Web3j} instance.
 *
 * <p>All methods block until the RPC call completes and throw {@link EvmException}
 * when every configured endpoint cannot be reached or reports an error. The
 * underlying client rotates through the configured RPC URLs on timeouts and
 * retryable HTTP errors.
 */
public class EvmClient {

    private static final Duration RECEIPT_POLL_INTERVAL = Duration.ofSeconds(2);

    private static final Duration RECEIPT_TIMEOUT = Duration.ofMinutes(5);

    private final Web3j web3j;

    private final EvmProperties properties;

    public EvmClient(Web3j web3j, EvmProperties properties) {
        this.web3j = Objects.requireNonNull(web3j, "web3j must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    /**
     * The human-readable network name from the configuration.
     */
    public String networkName() {
        return this.properties.getNetworkName();
    }

    /**
     * The chain id from the configuration.
     */
    public long configuredChainId() {
        return this.properties.getChainId();
    }

    /**
     * Reads the chain id reported by the connected node.
     */
    public BigInteger chainId() {
        try {
            EthChainId response = RpcSupport.requireSuccess(this.web3j.ethChainId().send(), "read the chain id");
            return response.getChainId();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the chain id from the RPC endpoint", ex);
        }
    }

    /**
     * Verifies that the node reports the configured chain id.
     * @throws EvmException if the node is on a different chain
     */
    public void verifyChainId() {
        BigInteger onChain = chainId();
        BigInteger configured = BigInteger.valueOf(this.properties.getChainId());
        if (!configured.equals(onChain)) {
            throw new EvmException(
                    "Configured chain id %d does not match chain id %s reported by network '%s'"
                            .formatted(this.properties.getChainId(), onChain, this.properties.getNetworkName()));
        }
    }

    /**
     * Returns the number of the latest mined block.
     */
    public BigInteger latestBlockNumber() {
        try {
            EthBlockNumber response = RpcSupport.requireSuccess(this.web3j.ethBlockNumber().send(),
                    "read the latest block number");
            return response.getBlockNumber();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the latest block number", ex);
        }
    }

    /**
     * Returns the native balance (wei) of an address.
     */
    public BigInteger balanceWei(String address) {
        try {
            EthGetBalance response = RpcSupport.requireSuccess(
                    this.web3j.ethGetBalance(address, DefaultBlockParameterName.LATEST).send(),
                    "read the balance of " + address);
            return response.getBalance();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the balance of " + address, ex);
        }
    }

    /**
     * Returns the native balance of an address denominated in ether.
     */
    public BigDecimal balanceEther(String address) {
        return Convert.fromWei(balanceWei(address).toString(), Unit.ETHER);
    }

    /**
     * Returns the pending transaction count (nonce) of an address.
     */
    public BigInteger transactionCount(String address) {
        try {
            EthGetTransactionCount response = RpcSupport.requireSuccess(
                    this.web3j.ethGetTransactionCount(address, DefaultBlockParameterName.PENDING).send(),
                    "read the transaction count of " + address);
            return response.getTransactionCount();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the transaction count of " + address, ex);
        }
    }

    /**
     * Returns the current gas price reported by the node.
     */
    public BigInteger gasPrice() {
        try {
            EthGasPrice response = RpcSupport.requireSuccess(this.web3j.ethGasPrice().send(),
                    "read the gas price");
            return response.getGasPrice();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the gas price", ex);
        }
    }

    /**
     * Waits for the transaction to be mined and to reach the configured number
     * of confirmations, then returns its receipt.
     */
    public TransactionReceipt awaitReceipt(String transactionHash) {
        return awaitReceipt(transactionHash, this.properties.getConfirmationsRequired());
    }

    /**
     * Waits for the transaction to be mined and to reach the requested number
     * of confirmations (at least one), then returns its receipt.
     */
    public TransactionReceipt awaitReceipt(String transactionHash, int confirmationsRequired) {
        Objects.requireNonNull(transactionHash, "transactionHash must not be null");
        int requiredConfirmations = Math.max(1, confirmationsRequired);
        long deadline = System.nanoTime() + RECEIPT_TIMEOUT.toNanos();

        TransactionReceipt receipt = null;
        while (receipt == null) {
            receipt = findReceipt(transactionHash);
            if (receipt == null) {
                pauseOrTimeout(deadline, transactionHash, requiredConfirmations);
            }
        }

        while (true) {
            BigInteger confirmations = latestBlockNumber()
                    .subtract(receipt.getBlockNumber())
                    .add(BigInteger.ONE);
            if (confirmations.compareTo(BigInteger.valueOf(requiredConfirmations)) >= 0) {
                return receipt;
            }
            pauseOrTimeout(deadline, transactionHash, requiredConfirmations);
        }
    }

    private TransactionReceipt findReceipt(String transactionHash) {
        try {
            EthGetTransactionReceipt response = RpcSupport.requireSuccess(
                    this.web3j.ethGetTransactionReceipt(transactionHash).send(),
                    "read the receipt of " + transactionHash);
            return response.getTransactionReceipt().orElse(null);
        }
        catch (IOException ex) {
            throw new EvmException("Unable to read the receipt of " + transactionHash, ex);
        }
    }

    private static void pauseOrTimeout(long deadline, String transactionHash, int requiredConfirmations) {
        if (System.nanoTime() >= deadline) {
            throw new EvmException(("Timed out after %d seconds waiting for transaction %s "
                    + "to reach %d confirmation(s)").formatted(RECEIPT_TIMEOUT.toSeconds(), transactionHash,
                            requiredConfirmations));
        }
        try {
            Thread.sleep(RECEIPT_POLL_INTERVAL.toMillis());
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EvmException("Interrupted while waiting for transaction " + transactionHash, ex);
        }
    }
}
