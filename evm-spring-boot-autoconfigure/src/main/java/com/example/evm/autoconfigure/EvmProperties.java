package com.example.evm.autoconfigure;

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
     * Ordered list of JSON-RPC endpoints. The first entry is used by the client.
     * Environment variable: WEB3_EVM_RPC_URLS (comma separated).
     */
    private List<String> rpcUrls = new ArrayList<>(List.of("https://sepolia.base.org"));

    /**
     * Number of block confirmations to wait for after sending a transaction.
     * Environment variable: WEB3_EVM_CONFIRMATIONS_REQUIRED.
     */
    private int confirmationsRequired = 2;

    /**
     * Address of the USDC ERC-20 contract.
     * Environment variable: WEB3_EVM_USDC_CONTRACT_ADDRESS.
     */
    private String usdcContractAddress = "0x036CbD53842c5426634e7929541eC2318f3dCF7e";

    /**
     * Hex-encoded private key of the wallet used to sign transactions.
     * Environment variable: WEB3_EVM_WALLET_PRIVATE_KEY.
     * When absent the client is read-only.
     */
    private String walletPrivateKey;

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

    public int getConfirmationsRequired() {
        return this.confirmationsRequired;
    }

    public void setConfirmationsRequired(int confirmationsRequired) {
        this.confirmationsRequired = confirmationsRequired;
    }

    public String getUsdcContractAddress() {
        return this.usdcContractAddress;
    }

    public void setUsdcContractAddress(String usdcContractAddress) {
        this.usdcContractAddress = usdcContractAddress;
    }

    public String getWalletPrivateKey() {
        return this.walletPrivateKey;
    }

    public void setWalletPrivateKey(String walletPrivateKey) {
        this.walletPrivateKey = walletPrivateKey;
    }

    @Override
    public String toString() {
        String redactedKey = (this.walletPrivateKey != null) ? "******" : "null";
        return ("EvmProperties{enabled=%s, networkName='%s', chainId=%d, rpcUrls=%s, "
                + "confirmationsRequired=%d, usdcContractAddress='%s', walletPrivateKey=%s}")
                .formatted(this.enabled, this.networkName, this.chainId, this.rpcUrls,
                        this.confirmationsRequired, this.usdcContractAddress, redactedKey);
    }
}
