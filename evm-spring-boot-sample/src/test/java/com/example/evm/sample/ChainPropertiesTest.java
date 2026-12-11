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
                .withProperty("app.chains.127823.rpc-urls", "https://node.shadownet.etherlink.com")
                .withProperty("app.chains.127823.usdc-contract-address",
                        "0x064455f03b93bc1cDb8197F718aa055AE3115400")
                .withProperty("app.chains.84532.builder-code", "bc_i6e6kxyz");

        ChainProperties properties = Binder.get(environment)
                .bind("app", Bindable.of(ChainProperties.class))
                .orElseThrow(IllegalStateException::new);

        ChainProperties.ChainPreset etherlink = properties.getChains().get(127823L);
        assertEquals("Etherlink Shadownet", etherlink.getNetworkName());
        assertEquals(List.of("https://node.shadownet.etherlink.com"), etherlink.getRpcUrls());
        assertEquals("0x064455f03b93bc1cDb8197F718aa055AE3115400", etherlink.getUsdcContractAddress());
        assertEquals("bc_i6e6kxyz", properties.getChains().get(84532L).getBuilderCode());
    }
}
