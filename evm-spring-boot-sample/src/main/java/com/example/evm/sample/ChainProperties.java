package com.example.evm.sample;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional per-chain presets exposed by the sample API.
 *
 * <p>Clients select a preset with {@code ?chainId=} or a {@code chainId} request
 * field. The RPC endpoints and the USDC contract address always come from this
 * server-side configuration, so clients never supply arbitrary RPC URLs.
 *
 * <p>Bind properties as {@code app.chains.<chainId>.*}, for example
 * {@code app.chains.84532.network-name}.
 */
@ConfigurationProperties(prefix = "app")
public class ChainProperties {

    /**
     * Chain presets keyed by EVM chain id.
     */
    private Map<Long, ChainPreset> chains = new LinkedHashMap<>();

    public Map<Long, ChainPreset> getChains() {
        return this.chains;
    }

    public void setChains(Map<Long, ChainPreset> chains) {
        this.chains = (chains != null) ? new LinkedHashMap<>(chains) : new LinkedHashMap<>();
    }

    /**
     * Connection settings for one optional chain.
     */
    public static class ChainPreset {

        private String networkName;

        private List<String> rpcUrls = new ArrayList<>();

        private String usdcContractAddress;

        private String builderCode;

        public String getNetworkName() {
            return this.networkName;
        }

        public void setNetworkName(String networkName) {
            this.networkName = networkName;
        }

        public List<String> getRpcUrls() {
            return this.rpcUrls;
        }

        public void setRpcUrls(List<String> rpcUrls) {
            this.rpcUrls = (rpcUrls != null) ? new ArrayList<>(rpcUrls) : new ArrayList<>();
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
    }
}
