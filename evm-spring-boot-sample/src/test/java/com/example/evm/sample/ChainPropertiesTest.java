package com.example.evm.sample;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ChainPropertiesTest {

    @Test
    void bindsChainPresetsByNumericChainId() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("app.chains.127823.network-name", "Etherlink Shadownet")
                .withProperty("app.chains.127823.rpc-urls", "https://etherlink.com,https://thirdweb.com")
                .withProperty("app.chains.127823.usdc-contract-address",
                        "0x5c1477b40b4a2B00feC4da7758173A68B3A0eda8")
                .withProperty("app.chains.84532.builder-code", "bc_i6e6kxyz");

        ChainProperties properties = Binder.get(environment)
                .bind("app", Bindable.of(ChainProperties.class))
                .orElseThrow(IllegalStateException::new);

        ChainProperties.ChainPreset etherlink = properties.getChains().get(127823L);
        assertEquals("Etherlink Shadownet", etherlink.getNetworkName());
        assertEquals(List.of("https://etherlink.com", "https://thirdweb.com"), etherlink.getRpcUrls());
        assertEquals("0x5c1477b40b4a2B00feC4da7758173A68B3A0eda8", etherlink.getUsdcContractAddress());
        assertEquals("bc_i6e6kxyz", properties.getChains().get(84532L).getBuilderCode());
    }
}
