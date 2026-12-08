package com.example.evm.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;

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

/**
 * Read and write access to the configured USDC ERC-20 contract.
 *
 * <p>Balance queries work without a signer. Sending a transfer requires an
 * {@link EvmTransactionSigner} bean, which is auto-configured from
 * {@code web3.evm.wallet-private-key} or supplied by the application (for
 * example to sign with AWS KMS, Google Cloud KMS or HashiCorp Vault). Transfer
 * calldata is attributed with {@code web3.evm.builder-code} following ERC-8021
 * unless the builder code is blank.
 */
public class UsdcService {

    private static final String ZERO_ADDRESS = "0x0000000000000000000000000000000000000000";

    private static final BigInteger GAS_LIMIT_MARGIN_PERCENT = BigInteger.valueOf(20);

    private static final BigInteger GAS_LIMIT_FLOOR = BigInteger.valueOf(21_000);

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
     * Transfers {@code amount} USDC from the configured wallet to
     * {@code recipient} and waits for the configured number of confirmations.
     * The transaction calldata carries the configured Base Builder Code as an
     * ERC-8021 suffix.
     * @return the successful transaction receipt
     * @throws IllegalStateException when no signer is configured
     * @throws EvmException when the node rejects the transaction or it reverts
     */
    public TransactionReceipt transfer(String recipient, BigDecimal amount) {
        EvmTransactionSigner signer = this.signer;
        if (signer == null) {
            throw new IllegalStateException("Cannot transfer USDC: set 'web3.evm.wallet-private-key' "
                    + "(environment variable WEB3_EVM_WALLET_PRIVATE_KEY) or provide an "
                    + "EvmTransactionSigner bean");
        }
        requireAddress(recipient, "recipient");
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Transfer amount must be positive");
        }
        int decimals = decimals();
        BigInteger units;
        try {
            units = amount.movePointRight(decimals).toBigIntegerExact();
        }
        catch (ArithmeticException ex) {
            throw new IllegalArgumentException(
                    "Transfer amount %s has more than %d decimal places".formatted(amount, decimals), ex);
        }

        this.evmClient.verifyChainId();

        String data = FunctionEncoder.encode(new Function("transfer",
                List.of(new Address(recipient), new Uint256(units)), List.of()));
        data = Erc8021Attribution.append(data, this.properties.getBuilderCode());
        return sendContractTransaction(signer, data);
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

    private static void requireAddress(String address, String name) {
        if (address == null || !address.matches("0x[0-9a-fA-F]{40}")) {
            throw new IllegalArgumentException("%s must be a 0x-prefixed 20-byte hex address".formatted(name));
        }
    }
}
