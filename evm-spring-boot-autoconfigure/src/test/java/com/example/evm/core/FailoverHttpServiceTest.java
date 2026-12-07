package com.example.evm.core;

import java.math.BigInteger;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.exceptions.ClientConnectionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FailoverHttpServiceTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    @Test
    void failsOverOnServerErrorAndSticksToTheHealthyEndpoint() throws Exception {
        try (RpcTestServer failing = RpcTestServer.status(503, "unavailable");
                RpcTestServer healthy = RpcTestServer.json("\"0x14a34\"");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(failing.url(), healthy.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                assertThat(web3j.ethChainId().send().getChainId())
                        .isEqualTo(BigInteger.valueOf(84532L));
                assertThat(service.currentUrl()).isEqualTo(healthy.url());
                assertThat(failing.requests()).isEqualTo(1);

                assertThat(web3j.ethChainId().send().getChainId())
                        .isEqualTo(BigInteger.valueOf(84532L));
                assertThat(failing.requests()).isEqualTo(1);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void failsOverOnRateLimit() throws Exception {
        try (RpcTestServer rateLimited = RpcTestServer.status(429, "too many requests");
                RpcTestServer healthy = RpcTestServer.json("\"0x14a34\"");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(rateLimited.url(), healthy.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                assertThat(web3j.ethChainId().send().getChainId())
                        .isEqualTo(BigInteger.valueOf(84532L));
                assertThat(service.currentUrl()).isEqualTo(healthy.url());
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void failsOverWhenTheFirstEndpointTimesOut() throws Exception {
        try (RpcTestServer slow = RpcTestServer.start(exchange -> {
            sleep(1_000);
            RpcTestServer.respond(exchange, 200, "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":\"0x14a34\"}");
        });
                RpcTestServer healthy = RpcTestServer.json("\"0x14a34\"");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(slow.url(), healthy.url()), Duration.ofMillis(250))) {
            Web3j web3j = Web3j.build(service);
            try {
                long startedAt = System.nanoTime();
                assertThat(web3j.ethChainId().send().getChainId())
                        .isEqualTo(BigInteger.valueOf(84532L));
                Duration elapsed = Duration.ofNanos(System.nanoTime() - startedAt);
                assertThat(elapsed).isLessThan(Duration.ofSeconds(1));
                assertThat(service.currentUrl()).isEqualTo(healthy.url());
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void doesNotFailOverOnUnauthorized() throws Exception {
        try (RpcTestServer unauthorized = RpcTestServer.status(401, "invalid api key");
                RpcTestServer healthy = RpcTestServer.json("\"0x14a34\"");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(unauthorized.url(), healthy.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                assertThatThrownBy(() -> web3j.ethChainId().send())
                        .isInstanceOf(ClientConnectionException.class);
                assertThat(healthy.requests()).isZero();
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void reportsFailureWhenEveryEndpointIsDown() throws Exception {
        try (RpcTestServer first = RpcTestServer.status(503, "unavailable");
                RpcTestServer second = RpcTestServer.status(502, "bad gateway");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(first.url(), second.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                assertThatThrownBy(() -> web3j.ethChainId().send())
                        .hasMessageContaining("All configured RPC endpoints failed");
                assertThat(first.requests()).isEqualTo(1);
                assertThat(second.requests()).isEqualTo(1);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void failsOverOnEthGetLogsLimitError() throws Exception {
        try (RpcTestServer limited = RpcTestServer.status(200,
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"error\":{\"code\":-32005,\"message\":\"query returned more than 10000 results\"}}");
                RpcTestServer healthy = RpcTestServer.json("[]");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(limited.url(), healthy.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                EthFilter filter = new EthFilter(DefaultBlockParameter.valueOf(BigInteger.ZERO),
                        DefaultBlockParameter.valueOf(BigInteger.ONE), "0x0000000000000000000000000000000000000001");
                EthLog response = web3j.ethGetLogs(filter).send();

                assertThat(response.hasError()).isFalse();
                assertThat(response.getLogs()).isEmpty();
                assertThat(service.currentUrl()).isEqualTo(healthy.url());
                assertThat(limited.requests()).isEqualTo(1);
                assertThat(healthy.requests()).isEqualTo(1);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void doesNotFailOverOnNonLimitEthGetLogsError() throws Exception {
        try (RpcTestServer failing = RpcTestServer.status(200,
                "{\"jsonrpc\":\"2.0\",\"id\":1,\"error\":{\"code\":-32602,\"message\":\"invalid filter params\"}}");
                RpcTestServer healthy = RpcTestServer.json("[]");
                FailoverHttpService service = new FailoverHttpService(
                        List.of(failing.url(), healthy.url()), TIMEOUT)) {
            Web3j web3j = Web3j.build(service);
            try {
                EthFilter filter = new EthFilter(DefaultBlockParameter.valueOf(BigInteger.ZERO),
                        DefaultBlockParameter.valueOf(BigInteger.ONE), "0x0000000000000000000000000000000000000001");
                EthLog response = web3j.ethGetLogs(filter).send();

                assertThat(response.hasError()).isTrue();
                assertThat(response.getError().getMessage()).isEqualTo("invalid filter params");
                assertThat(healthy.requests()).isZero();
                assertThat(service.currentUrl()).isEqualTo(failing.url());
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }
}
