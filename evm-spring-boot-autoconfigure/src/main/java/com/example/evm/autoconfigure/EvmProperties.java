package com.example.evm.autoconfigure;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for the EVM client.
 *
 * <p>Every property can be overridden through environment variables using Spring
 * Boot's relaxed binding, for example {@code WEB3_EVM_CHAIN_ID} for
 * {@code web3.evm.chain-id}.
 */
@ConfigurationProperties(prefix = "web3.evm")
public class EvmProperties {

    private static final BigDecimal DEFAULT_MAX_BATCH_GAS_FEE_ETH = new BigDecimal("0.01");

    /**
     * Whether the EVM auto-configuration is enabled.
     * Environment variable: WEB3_EVM_ENABLED.
     */
    private boolean enabled = true;

    /**
     * Human-readable name of the target network.
     * Environment variable: WEB3_EVM_NETWORK_NAME.
     */
    private String networkName = "base-sepolia";

    /**
     * EVM chain id of the target network. Defaults to Base Sepolia (84532).
     * Environment variable: WEB3_EVM_CHAIN_ID.
     */
    private long chainId = 84532L;

    /**
     * Ordered list of JSON-RPC endpoints. The client starts with the first entry
     * and fails over to the next one on timeouts, HTTP 429, HTTP 5xx responses and
     * eth_getLogs provider limit errors.
     * Environment variable: WEB3_EVM_RPC_URLS (comma separated).
     */
    private List<String> rpcUrls = new ArrayList<>(List.of("https://sepolia.base.org"));

    /**
     * Timeout applied to each RPC connection and request.
     * Environment variable: WEB3_EVM_RPC_TIMEOUT.
     */
    private Duration rpcTimeout = Duration.ofSeconds(5);

    /**
     * Number of block confirmations to wait for after sending a transaction.
     * Environment variable: WEB3_EVM_CONFIRMATIONS_REQUIRED.
     */
    private int confirmationsRequired = 2;

    /**
     * Whether the USDC deposit watcher is enabled.
     * Environment variable: WEB3_EVM_DEPOSITS_ENABLED.
     */
    private boolean depositsEnabled = true;

    /**
     * Interval between USDC deposit scans.
     * Environment variable: WEB3_EVM_DEPOSIT_POLL_INTERVAL.
     */
    private Duration depositPollInterval = Duration.ofSeconds(5);

    /**
     * Address whose incoming USDC transfers are reported as deposit events.
     * Defaults to the configured wallet address when absent.
     * Environment variable: WEB3_EVM_DEPOSIT_WATCH_ADDRESS.
     */
    private String depositWatchAddress;

    /**
     * First block scanned for USDC deposits. When absent the watcher starts at the
     * most recent block that can already have the required confirmations.
     * Environment variable: WEB3_EVM_DEPOSIT_START_BLOCK.
     */
    private Long depositStartBlock;

    /**
     * Address of the USDC ERC-20 contract.
     * Environment variable: WEB3_EVM_USDC_CONTRACT_ADDRESS.
     */
    private String usdcContractAddress = "0x036CbD53842c5426634e7929541eC2318f3dCF7e";

    /**
     * Base Builder Code attributed to USDC transfers as an ERC-8021 calldata
     * suffix. Set it to an empty value to send transfers without attribution.
     * Environment variable: WEB3_EVM_BUILDER_CODE.
     */
    private String builderCode = "bc_i6e6kxyz";

    /**
     * Hex-encoded private key of the wallet used to sign transactions.
     * Environment variable: WEB3_EVM_WALLET_PRIVATE_KEY.
     * When absent the client is read-only unless the application provides an
     * EvmTransactionSigner bean.
     */
    private String walletPrivateKey;

    /**
     * Maximum number of transfers accepted by a single
     * {@code UsdcService.batchTransfer} call.
     * Environment variable: WEB3_EVM_MAX_BATCH_SIZE.
     */
    private int maxBatchSize = 50;

    /**
     * Pre-flight gas circuit breaker for batch transfers. A batch whose
     * estimated total gas fee exceeds this amount of native coin (ETH) is
     * rejected before anything is signed. This prevents an accidental run on an
     * expensive L1 from spending a large amount on gas.
     * Environment variable: WEB3_EVM_MAX_BATCH_GAS_FEE_ETH.
     */
    private BigDecimal maxBatchGasFeeEth;

    /**
     * Short alias for {@link #maxBatchGasFeeEth}, bound from
     * {@code web3.evm.max-batch-fee-eth} / {@code WEB3_EVM_MAX_BATCH_FEE_ETH}.
     * The canonical property wins when both are configured.
     */
    private BigDecimal maxBatchFeeEth;

    public boolean isEnabled() {
        return this.enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getNetworkName() {
        return this.networkName;
    }

    public void setNetworkName(String networkName) {
        this.networkName = networkName;
    }

    public long getChainId() {
        return this.chainId;
    }

    public void setChainId(long chainId) {
        this.chainId = chainId;
    }

    public List<String> getRpcUrls() {
        return this.rpcUrls;
    }

    public void setRpcUrls(List<String> rpcUrls) {
        this.rpcUrls = (rpcUrls != null) ? new ArrayList<>(rpcUrls) : new ArrayList<>();
    }

    public Duration getRpcTimeout() {
        return this.rpcTimeout;
    }

    public void setRpcTimeout(Duration rpcTimeout) {
        this.rpcTimeout = rpcTimeout;
    }

    public int getConfirmationsRequired() {
        return this.confirmationsRequired;
    }

    public void setConfirmationsRequired(int confirmationsRequired) {
        this.confirmationsRequired = confirmationsRequired;
    }

    public boolean isDepositsEnabled() {
        return this.depositsEnabled;
    }

    public void setDepositsEnabled(boolean depositsEnabled) {
        this.depositsEnabled = depositsEnabled;
    }

    public Duration getDepositPollInterval() {
        return this.depositPollInterval;
    }

    public void setDepositPollInterval(Duration depositPollInterval) {
        this.depositPollInterval = depositPollInterval;
    }

    public String getDepositWatchAddress() {
        return this.depositWatchAddress;
    }

    public void setDepositWatchAddress(String depositWatchAddress) {
        this.depositWatchAddress = depositWatchAddress;
    }

    public Long getDepositStartBlock() {
        return this.depositStartBlock;
    }

    public void setDepositStartBlock(Long depositStartBlock) {
        this.depositStartBlock = depositStartBlock;
    }

    public String getUsdcContractAddress() {
        return this.usdcContractAddress;
    }

    public void setUsdcContractAddress(String usdcContractAddress) {
        this.usdcContractAddress = usdcContractAddress;
    }

    public String getBuilderCode() {
        return this.builderCode;
    }

    public void setBuilderCode(String builderCode) {
        this.builderCode = builderCode;
    }

    public String getWalletPrivateKey() {
        return this.walletPrivateKey;
    }

    public void setWalletPrivateKey(String walletPrivateKey) {
        this.walletPrivateKey = walletPrivateKey;
    }

    public int getMaxBatchSize() {
        return this.maxBatchSize;
    }

    public void setMaxBatchSize(int maxBatchSize) {
        this.maxBatchSize = maxBatchSize;
    }

    public BigDecimal getMaxBatchGasFeeEth() {
        if (this.maxBatchGasFeeEth != null) {
            return this.maxBatchGasFeeEth;
        }
        return (this.maxBatchFeeEth != null) ? this.maxBatchFeeEth : DEFAULT_MAX_BATCH_GAS_FEE_ETH;
    }

    public void setMaxBatchGasFeeEth(BigDecimal maxBatchGasFeeEth) {
        this.maxBatchGasFeeEth = maxBatchGasFeeEth;
    }

    public BigDecimal getMaxBatchFeeEth() {
        return this.maxBatchFeeEth;
    }

    public void setMaxBatchFeeEth(BigDecimal maxBatchFeeEth) {
        this.maxBatchFeeEth = maxBatchFeeEth;
    }

    @Override
    public String toString() {
        String redactedKey = (this.walletPrivateKey != null) ? "******" : "null";
        return ("EvmProperties{enabled=%s, networkName='%s', chainId=%d, rpcUrls=%s, "
                + "rpcTimeout=%s, confirmationsRequired=%d, depositsEnabled=%s, "
                + "depositPollInterval=%s, depositWatchAddress='%s', depositStartBlock=%s, "
                + "usdcContractAddress='%s', builderCode='%s', walletPrivateKey=%s, "
                + "maxBatchSize=%d, maxBatchGasFeeEth=%s}")
                .formatted(this.enabled, this.networkName, this.chainId, this.rpcUrls,
                        this.rpcTimeout, this.confirmationsRequired, this.depositsEnabled,
                        this.depositPollInterval, this.depositWatchAddress, this.depositStartBlock,
                        this.usdcContractAddress, this.builderCode, redactedKey,
                        this.maxBatchSize, getMaxBatchGasFeeEth());
    }
}
