package com.example.evm.core;

import java.math.BigInteger;
import java.time.Duration;
import java.util.List;

import com.example.evm.autoconfigure.EvmProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.Status;
import org.web3j.protocol.Web3j;

import static org.assertj.core.api.Assertions.assertThat;

class EvmHealthIndicatorTest {

    private static final String SIGNER_ADDRESS = "0x1111111111111111111111111111111111111111";

    @Test
    void reportsUpWithNetworkAndEndpointDetails() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (RpcTestServer server = RpcTestServer.start(exchange -> {
            JsonNode request = mapper.readTree(exchange.getRequestBody().readAllBytes());
            String method = request.path("method").asText();
            String result = ("eth_chainId".equals(method)) ? "\"0x14a34\"" : "\"0x64\"";
            RpcTestServer.respond(exchange, 200,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}");
        });
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                EvmProperties properties = properties(server.url());
                EvmHealthIndicator indicator = new EvmHealthIndicator(new EvmClient(web3j, properties),
                        properties, service, signer());

                Health health = indicator.health();

                assertThat(health.getStatus()).isEqualTo(Status.UP);
                assertThat(health.getDetails()).containsEntry("network", "base-sepolia")
                        .containsEntry("chainId", 84532L)
                        .containsEntry("rpcUrl", server.url())
                        .containsEntry("rpcEndpoints", 1)
                        .containsEntry("signerAddress", SIGNER_ADDRESS);
                assertThat((BigInteger) health.getDetails().get("latestBlock"))
                        .isEqualTo(BigInteger.valueOf(100L));
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void reportsDownWhenTheEndpointFails() throws Exception {
        try (RpcTestServer server = RpcTestServer.status(503, "unavailable");
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(1))) {
            Web3j web3j = Web3j.build(service);
            try {
                EvmProperties properties = properties(server.url());
                EvmHealthIndicator indicator = new EvmHealthIndicator(new EvmClient(web3j, properties),
                        properties, service);

                Health health = indicator.health();

                assertThat(health.getStatus()).isEqualTo(Status.DOWN);
                assertThat(health.getDetails()).containsEntry("network", "base-sepolia");
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    private static EvmTransactionSigner signer() {
        return new EvmTransactionSigner() {

            @Override
            public String getAddress() {
                return SIGNER_ADDRESS;
            }

            @Override
            public String signTransaction(EvmTransactionRequest transaction) {
                throw new UnsupportedOperationException("Not used by the health indicator");
            }
        };
    }

    private static EvmProperties properties(String rpcUrl) {
        EvmProperties properties = new EvmProperties();
        properties.setRpcUrls(List.of(rpcUrl));
        properties.setRpcTimeout(Duration.ofSeconds(2));
        return properties;
    }
}
