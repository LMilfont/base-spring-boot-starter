package com.example.evm.sample;

import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChainPropertiesTest {

    @Test
    void bindsChainPresetsByNumericChainId() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.chains.127823.network-name", "Etherlink Shadownet")
                .withProperty("app.chains.127823.rpc-urls",
                        "https://node.shadownet.etherlink.com,https://127823.rpc.thirdweb.com")
                .withProperty("app.chains.127823.usdc-contract-address",
                        "0x5c1477b40b4a2B00feC4da7758173A68B3A0eda8")
                .withProperty("app.chains.84532.builder-code", "bc_i6e6kxyz");

        ChainProperties properties = Binder.get(environment)
                .bind("app", Bindable.of(ChainProperties.class))
                .orElseThrow(IllegalStateException::new);

        ChainProperties.ChainPreset etherlink = properties.getChains().get(127823L);
        assertEquals("Etherlink Shadownet", etherlink.getNetworkName());
        assertEquals(List.of("https://node.shadownet.etherlink.com", "https://127823.rpc.thirdweb.com"),
                etherlink.getRpcUrls());
        assertEquals("0x5c1477b40b4a2B00feC4da7758173A68B3A0eda8", etherlink.getUsdcContractAddress());
        assertEquals("bc_i6e6kxyz", properties.getChains().get(84532L).getBuilderCode());
    }

    @Test
    void bindsEveryRpcUrlFromApplicationYaml() throws IOException {
        MockEnvironment environment = new MockEnvironment();
        new YamlPropertySourceLoader().load("application.yml",
                new ClassPathResource("application.yml"))
                .forEach(environment.getPropertySources()::addLast);

        ChainProperties properties = Binder.get(environment)
                .bind("app", Bindable.of(ChainProperties.class))
                .orElseThrow(IllegalStateException::new);

        assertEquals(List.of(
                "https://sepolia.base.org",
                "https://base-sepolia-rpc.publicnode.com",
                "https://base-sepolia.drpc.org",
                "https://base-sepolia.gateway.tenderly.co"),
                properties.getChains().get(84532L).getRpcUrls());
        assertEquals(List.of(
                "https://forno.celo-sepolia.celo-testnet.org",
                "https://celo-sepolia.drpc.org",
                "https://11142220.rpc.thirdweb.com",
                "https://celo-sepolia.gateway.tenderly.co"),
                properties.getChains().get(11142220L).getRpcUrls());
    }
}
