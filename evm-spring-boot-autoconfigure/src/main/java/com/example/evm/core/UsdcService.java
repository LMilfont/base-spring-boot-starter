package com.example.evm.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.example.evm.autoconfigure.EvmProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameterName;
import org.web3j.protocol.core.methods.request.Transaction;
import org.web3j.protocol.core.methods.response.EthCall;
import org.web3j.protocol.core.methods.response.EthEstimateGas;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.utils.Convert;
import org.web3j.utils.Convert.Unit;

/**
 * Read and write access to the configured USDC ERC-20 contract.
 *
 * <p>Balance queries work without a signer. Sending a transfer requires an
 * {@link EvmTransactionSigner} bean, which is auto-configured from
 * {@code web3.evm.wallet-private-key} or supplied by the application (for
 * example to sign with AWS KMS, Google Cloud KMS or HashiCorp Vault). Transfer
 * calldata is attributed with {@code web3.evm.builder-code} following ERC-8021
 * unless the builder code is blank.
 *
 * <p>{@link #batchTransfer(List)} adds production guardrails: the batch size is
 * capped by {@code web3.evm.max-batch-size}, the estimated total gas fee is
 * checked against {@code web3.evm.max-batch-gas-fee-eth} before anything is
 * signed, and the sender must be able to pay that fee. The pending nonce is
 * fetched once and incremented locally for every transfer, and all receipts are
 * then awaited concurrently on Java 21 virtual threads.
 */
public class UsdcService {

    private static final String ZERO_ADDRESS = "0x0000000000000000000000000000000000000000";

    private static final BigInteger GAS_LIMIT_MARGIN_PERCENT = BigInteger.valueOf(20);

    private static final BigInteger GAS_LIMIT_FLOOR = BigInteger.valueOf(21_000);

    /**
     * Conservative fallback used by {@link #estimateBatchGasFeeEth(int)} when a
     * representative transfer cannot be estimated without a funded signer.
     */
    private static final BigInteger DEFAULT_TRANSFER_GAS_LIMIT = BigInteger.valueOf(100_000);

    private static final String NO_SIGNER_MESSAGE = "Cannot transfer USDC: set 'web3.evm.wallet-private-key' "
            + "(environment variable WEB3_EVM_WALLET_PRIVATE_KEY) or provide an "
            + "EvmTransactionSigner bean";

    private final Web3j web3j;

    private final EvmClient evmClient;

    private final EvmProperties properties;

    private final EvmTransactionSigner signer;

    private volatile Integer tokenDecimals;

    public UsdcService(Web3j web3j, EvmClient evmClient, EvmProperties properties,
            EvmTransactionSigner signer) {
        this.web3j = web3j;
        this.evmClient = evmClient;
        this.properties = properties;
        this.signer = signer;
    }

    /**
     * @deprecated inject an {@link EvmTransactionSigner} instead
     */
    @Deprecated
    public UsdcService(Web3j web3j, EvmClient evmClient, EvmProperties properties,
            ObjectProvider<Credentials> credentials) {
        this(web3j, evmClient, properties, adaptCredentials(credentials));
    }

    /**
     * The configured USDC contract address.
     */
    public String contractAddress() {
        return this.properties.getUsdcContractAddress();
    }

    /**
     * Number of decimals used by USDC (read from the contract, usually 6).
     */
    public int decimals() {
        Integer cached = this.tokenDecimals;
        if (cached == null) {
            cached = callUint256("decimals", List.of()).intValueExact();
            this.tokenDecimals = cached;
        }
        return cached;
    }

    /**
     * Raw USDC balance (smallest unit) of an address.
     */
    public BigInteger balanceOf(String owner) {
        requireAddress(owner, "owner");
        return callUint256("balanceOf", List.of(new Address(owner)));
    }

    /**
     * USDC balance of an address scaled by {@link #decimals()}.
     */
    public BigDecimal formattedBalanceOf(String owner) {
        return new BigDecimal(balanceOf(owner)).movePointLeft(decimals());
    }

    /**
     * Estimates the native-coin (ETH) gas fee of a batch with
     * {@code transferCount} transfers at the current gas price.
     *
     * <p>The estimate is {@code currentGasPrice * gasLimit * transferCount},
     * where {@code gasLimit} is a representative ERC-20 transfer gas limit
     * (including the usual safety margin). Use it to preview the amount that
     * {@code web3.evm.max-batch-gas-fee-eth} will check.
     * @param transferCount number of transfers in the batch
     * @return estimated total fee in ETH
     * @throws IllegalArgumentException when {@code transferCount} is negative
     */
    public BigDecimal estimateBatchGasFeeEth(int transferCount) {
        if (transferCount < 0) {
            throw new IllegalArgumentException("transferCount must not be negative");
        }
        if (transferCount == 0) {
            return BigDecimal.ZERO;
        }
        BigInteger gasPrice = this.evmClient.gasPrice();
        BigInteger totalGasLimit = representativeTransferGasLimit()
                .multiply(BigInteger.valueOf(transferCount));
        return toEther(gasPrice.multiply(totalGasLimit));
    }

    /**
     * Transfers {@code amount} USDC from the configured wallet to
     * {@code recipient} and waits for the configured number of confirmations.
     * The transaction calldata carries the configured Base Builder Code as an
     * ERC-8021 suffix.
     * @return the successful transaction receipt
     * @throws IllegalStateException when no signer is configured
     * @throws EvmException when the node rejects the transaction or it reverts
     */
    public TransactionReceipt transfer(String recipient, BigDecimal amount) {
        EvmTransactionSigner signer = requireSigner();
        requireAddress(recipient, "recipient");
        BigInteger units = toUnits(amount, decimals(), "Transfer amount");

        this.evmClient.verifyChainId();

        String data = encodeTransferData(recipient, units);
        return sendContractTransaction(signer, data);
    }

    /**
     * Sends several USDC transfers with production safety guardrails.
     *
     * <p>Before signing or broadcasting anything the method verifies that the
     * batch size is within {@code web3.evm.max-batch-size}, that the estimated
     * total gas fee is at most {@code web3.evm.max-batch-gas-fee-eth}, and that
     * the sender native balance covers that fee.
     *
     * <p>The pending nonce is fetched once and incremented locally for each
     * item, so transactions are broadcast with a gap-free nonce sequence even
     * when an RPC endpoint is rate limited. Every transfer carries the
     * configured ERC-8021 builder-code suffix. Receipts are awaited
     * concurrently on Java 21 virtual threads.
     * @param transfers transfers to send; must contain between one and
     * {@code web3.evm.max-batch-size} items
     * @return one {@link BatchTransferResult} per input item, in input order
     * @throws IllegalStateException when no signer is configured
     * @throws IllegalArgumentException when the list or an item is invalid
     * @throws EvmException when a guardrail blocks the batch or broadcasting
     * fails
     */
    public List<BatchTransferResult> batchTransfer(List<UsdcTransferItem> transfers) {
        EvmTransactionSigner signer = requireSigner();
        if (transfers == null || transfers.isEmpty()) {
            throw new IllegalArgumentException("Batch transfer requires at least one transfer");
        }

        int maxBatchSize = this.properties.getMaxBatchSize();
        if (maxBatchSize <= 0) {
            throw new EvmException("Invalid batch configuration: web3.evm.max-batch-size must be positive "
                    + "(environment variable WEB3_EVM_MAX_BATCH_SIZE)");
        }
        if (transfers.size() > maxBatchSize) {
            throw new EvmException(("Batch of %d transfers exceeds the maximum batch size of %d "
                    + "(web3.evm.max-batch-size / WEB3_EVM_MAX_BATCH_SIZE)")
                    .formatted(transfers.size(), maxBatchSize));
        }

        int decimals = decimals();
        List<PreparedTransfer> prepared = new ArrayList<>(transfers.size());
        for (int index = 0; index < transfers.size(); index++) {
            UsdcTransferItem item = transfers.get(index);
            if (item == null) {
                throw new IllegalArgumentException("transfers[%d] must not be null".formatted(index));
            }
            requireAddress(item.recipient(), "transfers[%d].recipient".formatted(index));
            BigInteger units = toUnits(item.amount(), decimals, "transfers[%d].amount".formatted(index));
            prepared.add(new PreparedTransfer(item, encodeTransferData(item.recipient(), units)));
        }

        this.evmClient.verifyChainId();

        String from = signer.getAddress();
        String contract = contractAddress();
        BigInteger gasPrice = this.evmClient.gasPrice();

        List<PreparedTransfer> withGas = new ArrayList<>(prepared.size());
        BigInteger totalGasLimit = BigInteger.ZERO;
        for (PreparedTransfer transfer : prepared) {
            BigInteger gasLimit = estimateGas(from, contract, transfer.data());
            withGas.add(new PreparedTransfer(transfer.item(), transfer.data(), gasLimit));
            totalGasLimit = totalGasLimit.add(gasLimit);
        }

        BigInteger estimatedFeeWei = gasPrice.multiply(totalGasLimit);
        BigDecimal estimatedFeeEth = toEther(estimatedFeeWei);
        BigDecimal maxFeeEth = this.properties.getMaxBatchGasFeeEth();
        if (maxFeeEth != null && estimatedFeeEth.compareTo(maxFeeEth) > 0) {
            throw new EvmException(("Batch gas fee circuit breaker: %d transfers are estimated to cost %s ETH "
                    + "in gas, exceeding the configured maximum of %s ETH "
                    + "(web3.evm.max-batch-gas-fee-eth / WEB3_EVM_MAX_BATCH_GAS_FEE_ETH). "
                    + "Reduce the batch size or raise the limit deliberately.")
                    .formatted(transfers.size(), amount(estimatedFeeEth), amount(maxFeeEth)));
        }

        BigInteger balanceWei = this.evmClient.balanceWei(from);
        if (balanceWei.compareTo(estimatedFeeWei) < 0) {
            throw new EvmException(("Sender %s has %s ETH but the batch gas fee is estimated at %s ETH "
                    + "(%d transfers). Fund the wallet or reduce the batch size.")
                    .formatted(from, amount(toEther(balanceWei)), amount(estimatedFeeEth), transfers.size()));
        }

        BigInteger nonce = this.evmClient.transactionCount(from);

        List<BroadcastTransfer> broadcasts = new ArrayList<>(withGas.size());
        for (int index = 0; index < withGas.size(); index++) {
            PreparedTransfer transfer = withGas.get(index);
            EvmTransactionRequest transaction = EvmTransactionRequest.legacy(this.properties.getChainId(),
                    nonce.add(BigInteger.valueOf(index)), gasPrice, transfer.gasLimit(), contract,
                    BigInteger.ZERO, transfer.data());
            String transactionHash = signer.sendTransaction(this.web3j, transaction);
            broadcasts.add(new BroadcastTransfer(transfer.item(), transactionHash));
        }

        return awaitBatchReceipts(broadcasts);
    }

    private TransactionReceipt sendContractTransaction(EvmTransactionSigner signer, String data) {
        String from = signer.getAddress();
        String contract = contractAddress();
        BigInteger nonce = this.evmClient.transactionCount(from);
        BigInteger gasPrice = this.evmClient.gasPrice();
        BigInteger gasLimit = estimateGas(from, contract, data);

        EvmTransactionRequest transaction = EvmTransactionRequest.legacy(this.properties.getChainId(),
                nonce, gasPrice, gasLimit, contract, BigInteger.ZERO, data);
        String transactionHash = signer.sendTransaction(this.web3j, transaction);
        TransactionReceipt receipt = this.evmClient.awaitReceipt(transactionHash);
        if (!receipt.isStatusOK()) {
            throw new EvmException("USDC transfer reverted in transaction " + transactionHash);
        }
        return receipt;
    }

    private List<BatchTransferResult> awaitBatchReceipts(List<BroadcastTransfer> broadcasts) {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<BatchTransferResult>> futures = new ArrayList<>(broadcasts.size());
            for (BroadcastTransfer broadcast : broadcasts) {
                futures.add(executor.submit(() -> awaitBatchReceipt(broadcast)));
            }

            List<BatchTransferResult> results = new ArrayList<>(broadcasts.size());
            for (int index = 0; index < futures.size(); index++) {
                BroadcastTransfer broadcast = broadcasts.get(index);
                try {
                    results.add(futures.get(index).get());
                }
                catch (ExecutionException ex) {
                    results.add(new BatchTransferResult(broadcast.item(), broadcast.transactionHash(), null,
                            errorMessage(ex.getCause())));
                }
            }
            return results;
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EvmException("Interrupted while waiting for batch transaction receipts", ex);
        }
    }

    private BatchTransferResult awaitBatchReceipt(BroadcastTransfer broadcast) {
        try {
            TransactionReceipt receipt = this.evmClient.awaitReceipt(broadcast.transactionHash());
            if (!receipt.isStatusOK()) {
                return new BatchTransferResult(broadcast.item(), broadcast.transactionHash(), receipt,
                        "USDC transfer reverted in transaction " + broadcast.transactionHash());
            }
            return new BatchTransferResult(broadcast.item(), broadcast.transactionHash(), receipt, null);
        }
        catch (RuntimeException ex) {
            return new BatchTransferResult(broadcast.item(), broadcast.transactionHash(), null, errorMessage(ex));
        }
    }

    private BigInteger representativeTransferGasLimit() {
        EvmTransactionSigner currentSigner = this.signer;
        String from = (currentSigner != null) ? currentSigner.getAddress() : ZERO_ADDRESS;
        String data = encodeTransferData(from, BigInteger.ONE);
        try {
            return estimateGas(from, contractAddress(), data);
        }
        catch (EvmException ex) {
            return DEFAULT_TRANSFER_GAS_LIMIT;
        }
    }

    private String encodeTransferData(String recipient, BigInteger units) {
        String data = FunctionEncoder.encode(new Function("transfer",
                List.of(new Address(recipient), new Uint256(units)), List.of()));
        return Erc8021Attribution.append(data, this.properties.getBuilderCode());
    }

    private EvmTransactionSigner requireSigner() {
        EvmTransactionSigner currentSigner = this.signer;
        if (currentSigner == null) {
            throw new IllegalStateException(NO_SIGNER_MESSAGE);
        }
        return currentSigner;
    }

    private static EvmTransactionSigner adaptCredentials(ObjectProvider<Credentials> credentials) {
        Credentials signer = credentials.getIfAvailable();
        return (signer != null) ? new LocalPrivateKeyTransactionSigner(signer) : null;
    }

    private BigInteger estimateGas(String from, String contract, String data) {
        try {
            EthEstimateGas response = RpcSupport.requireSuccess(
                    this.web3j.ethEstimateGas(Transaction.createEthCallTransaction(from, contract, data)).send(),
                    "estimate the transfer gas");
            BigInteger estimate = response.getAmountUsed();
            return estimate
                    .add(estimate.multiply(GAS_LIMIT_MARGIN_PERCENT).divide(BigInteger.valueOf(100)))
                    .max(GAS_LIMIT_FLOOR);
        }
        catch (IOException ex) {
            throw new EvmException("Unable to estimate the USDC transfer gas", ex);
        }
    }

    private BigInteger callUint256(String functionName, List<Type> inputs) {
        Function function = new Function(functionName, inputs, List.of(new TypeReference<Uint256>() {
        }));
        String data = FunctionEncoder.encode(function);
        try {
            EthCall response = RpcSupport.requireSuccess(
                    this.web3j.ethCall(
                            Transaction.createEthCallTransaction(ZERO_ADDRESS, contractAddress(), data),
                            DefaultBlockParameterName.LATEST).send(),
                    "call " + functionName + " on " + contractAddress());
            List<Type> values = FunctionReturnDecoder.decode(response.getValue(), function.getOutputParameters());
            if (values.isEmpty() || !(values.get(0) instanceof Uint256 value)) {
                throw new EvmException(
                        "Unexpected response while calling %s on %s".formatted(functionName, contractAddress()));
            }
            return value.getValue();
        }
        catch (IOException ex) {
            throw new EvmException("Unable to call " + functionName + " on " + contractAddress(), ex);
        }
    }

    private static BigInteger toUnits(BigDecimal amount, int decimals, String description) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException(description + " must be positive");
        }
        try {
            return amount.movePointRight(decimals).toBigIntegerExact();
        }
        catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "%s %s has more than %d decimal places".formatted(description, amount, decimals), ex);
        }
    }

    private static BigDecimal toEther(BigInteger wei) {
        return Convert.fromWei(new BigDecimal(wei), Unit.ETHER).stripTrailingZeros();
    }

    private static String amount(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static String errorMessage(Throwable throwable) {
        String message = throwable.getMessage();
        return (message != null && !message.isBlank()) ? message : throwable.getClass().getSimpleName();
    }

    private static void requireAddress(String address, String name) {
        if (address == null || !address.matches("0x[0-9a-fA-F]{40}")) {
            throw new IllegalArgumentException("%s must be a 0x-prefixed 20-byte hex address".formatted(name));
        }
    }

    private record PreparedTransfer(UsdcTransferItem item, String data, BigInteger gasLimit) {

        PreparedTransfer(UsdcTransferItem item, String data) {
            this(item, data, null);
        }
    }

    private record BroadcastTransfer(UsdcTransferItem item, String transactionHash) {
    }
}
