package com.example.evm.sample;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.example.evm.autoconfigure.EvmProperties;
import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.FailoverHttpService;
import com.example.evm.core.UsdcService;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.web3j.protocol.Web3j;

/**
 * Resolves the {@link EvmClient} and {@link UsdcService} for the default chain
 * or for one of the optional {@code app.chains} presets.
 *
 * <p>Requests without a chain id, or with the configured
 * {@code web3.evm.chain-id}, use the auto-configured beans. Any other chain id
 * must be present under {@code app.chains}; its clients are created lazily with
 * the existing {@link EvmTransactionSigner} and cached for later requests.
 */
@Component
public class ChainServiceRegistry implements DisposableBean {

    private final EvmProperties defaultProperties;

    private final ObjectProvider<EvmTransactionSigner> signer;

    private final ChainProperties chainProperties;

    private final Map<Long, ChainServices> customChains = new ConcurrentHashMap<>();

    private final List<Web3j> customWeb3jClients = new CopyOnWriteArrayList<>();

    private final ChainServices defaultServices;

    public ChainServiceRegistry(EvmClient defaultEvmClient, UsdcService defaultUsdcService,
            EvmProperties defaultProperties, ObjectProvider<EvmTransactionSigner> signer,
            ChainProperties chainProperties) {
        this.defaultProperties = defaultProperties;
        this.signer = signer;
        this.chainProperties = chainProperties;
        this.defaultServices = new ChainServices(defaultEvmClient, defaultUsdcService,
                defaultProperties.getNetworkName(), defaultProperties.getChainId());
    }

    /**
     * Resolves the clients for {@code chainId}. A {@code null} value or the
     * default configured chain id returns the auto-configured beans.
     * @throws IllegalArgumentException when the chain id is not configured
     */
    public ChainServices resolve(Long chainId) {
        if (chainId == null || chainId.longValue() == this.defaultProperties.getChainId()) {
            return this.defaultServices;
        }
        ChainProperties.ChainPreset preset = this.chainProperties.getChains().get(chainId);
        if (preset == null) {
            throw new IllegalArgumentException(("chainId %d is not configured under app.chains. "
                    + "Configured chain ids: %s").formatted(chainId, configuredChainIds()));
        }
        return this.customChains.computeIfAbsent(chainId, id -> create(id, preset));
    }

    private ChainServices create(long chainId, ChainProperties.ChainPreset preset) {
        if (preset.getRpcUrls() == null || preset.getRpcUrls().isEmpty()) {
            throw new IllegalArgumentException(
                    "app.chains.%d.rpc-urls must contain at least one JSON-RPC URL".formatted(chainId));
        }
        if (!StringUtils.hasText(preset.getUsdcContractAddress())) {
            throw new IllegalArgumentException(
                    "app.chains.%d.usdc-contract-address must be configured".formatted(chainId));
        }

        EvmProperties properties = chainProperties(chainId, preset);
        FailoverHttpService httpService = new FailoverHttpService(properties.getRpcUrls(),
                properties.getRpcTimeout());
        Web3j web3j = Web3j.build(httpService);
        this.customWeb3jClients.add(web3j);

        EvmClient evmClient = new EvmClient(web3j, properties);
        UsdcService usdcService = new UsdcService(web3j, evmClient, properties,
                this.signer.getIfAvailable());
        return new ChainServices(evmClient, usdcService, properties.getNetworkName(), chainId);
    }

    private EvmProperties chainProperties(long chainId, ChainProperties.ChainPreset preset) {
        EvmProperties properties = new EvmProperties();
        properties.setNetworkName(preset.getNetworkName());
        properties.setChainId(chainId);
        properties.setRpcUrls(preset.getRpcUrls());
        properties.setUsdcContractAddress(preset.getUsdcContractAddress());
        properties.setBuilderCode(preset.getBuilderCode());
        properties.setRpcTimeout(this.defaultProperties.getRpcTimeout());
        properties.setConfirmationsRequired(this.defaultProperties.getConfirmationsRequired());
        properties.setMaxBatchSize(this.defaultProperties.getMaxBatchSize());
        properties.setMaxBatchGasFeeEth(this.defaultProperties.getMaxBatchGasFeeEth());
        properties.setMaxBatchFeeEth(this.defaultProperties.getMaxBatchFeeEth());
        return properties;
    }

    private List<Long> configuredChainIds() {
        return this.chainProperties.getChains().keySet().stream().sorted().toList();
    }

    @Override
    public void destroy() {
        this.customChains.clear();
        for (Web3j web3j : this.customWeb3jClients) {
            web3j.shutdown();
        }
        this.customWeb3jClients.clear();
    }

    /**
     * The clients and network metadata for one resolved chain.
     */
    public record ChainServices(EvmClient evmClient, UsdcService usdcService, String networkName,
            long chainId) {
    }
}
