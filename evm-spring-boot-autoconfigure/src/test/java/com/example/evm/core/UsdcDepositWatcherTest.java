package com.example.evm.core;

import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.example.evm.autoconfigure.EvmProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.web3j.crypto.Credentials;
import org.web3j.protocol.Web3j;

import static org.assertj.core.api.Assertions.assertThat;

class UsdcDepositWatcherTest {

    private static final String CONTRACT = "0x036CbD53842c5426634e7929541eC2318f3dCF7e";

    private static final String WATCH_ADDRESS = "0x1111111111111111111111111111111111111111";

    private static final String OTHER_ADDRESS = "0x2222222222222222222222222222222222222222";

    private static final String TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

    private static final String TRANSACTION_HASH = "0x" + "ab".repeat(32);

    @Test
    void publishesAConfirmedDepositEvent() throws Exception {
        AtomicInteger logRequests = new AtomicInteger();
        try (RpcTestServer server = transferServer(WATCH_ADDRESS, logRequests);
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            UsdcDepositWatcher watcher = null;
            try {
                EvmProperties properties = watcherProperties(server.url());
                EvmClient evmClient = new EvmClient(web3j, properties);
                UsdcService usdcService = new UsdcService(web3j, evmClient, properties, credentialsProvider());
                CountDownLatch delivered = new CountDownLatch(1);
                AtomicReference<UsdcDepositConfirmedEvent> received = new AtomicReference<>();
                ApplicationEventPublisher publisher = event -> {
                    if (event instanceof UsdcDepositConfirmedEvent deposit) {
                        received.set(deposit);
                        delivered.countDown();
                    }
                };
                watcher = new UsdcDepositWatcher(web3j, evmClient, usdcService, properties, publisher,
                        credentialsProvider());
                watcher.start();

                assertThat(delivered.await(5, TimeUnit.SECONDS)).isTrue();
                UsdcDepositConfirmedEvent event = received.get();
                assertThat(event.transactionHash()).isEqualTo(TRANSACTION_HASH);
                assertThat(event.from()).isEqualTo(OTHER_ADDRESS);
                assertThat(event.to()).isEqualTo(WATCH_ADDRESS);
                assertThat(event.amount()).isEqualByComparingTo("1.5");
                assertThat(event.amountRaw()).isEqualTo(BigInteger.valueOf(1_500_000L));
                assertThat(event.decimals()).isEqualTo(6);
                assertThat(event.blockNumber()).isEqualTo(BigInteger.valueOf(20L));
                assertThat(event.confirmations()).isEqualTo(1);
                assertThat(event.contractAddress()).isEqualTo(CONTRACT);
                assertThat(logRequests.get()).isPositive();
            }
            finally {
                if (watcher != null) {
                    watcher.stop();
                }
                web3j.shutdown();
            }
        }
    }

    @Test
    void ignoresTransfersToAnotherAddress() throws Exception {
        AtomicInteger logRequests = new AtomicInteger();
        try (RpcTestServer server = transferServer(OTHER_ADDRESS, logRequests);
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            UsdcDepositWatcher watcher = null;
            try {
                EvmProperties properties = watcherProperties(server.url());
                EvmClient evmClient = new EvmClient(web3j, properties);
                UsdcService usdcService = new UsdcService(web3j, evmClient, properties, credentialsProvider());
                CountDownLatch delivered = new CountDownLatch(1);
                ApplicationEventPublisher publisher = event -> delivered.countDown();
                watcher = new UsdcDepositWatcher(web3j, evmClient, usdcService, properties, publisher,
                        credentialsProvider());
                watcher.start();

                assertThat(delivered.await(700, TimeUnit.MILLISECONDS)).isFalse();
                assertThat(logRequests.get()).isPositive();
            }
            finally {
                if (watcher != null) {
                    watcher.stop();
                }
                web3j.shutdown();
            }
        }
    }

    private static EvmProperties watcherProperties(String rpcUrl) {
        EvmProperties properties = new EvmProperties();
        properties.setRpcUrls(List.of(rpcUrl));
        properties.setRpcTimeout(Duration.ofSeconds(2));
        properties.setConfirmationsRequired(1);
        properties.setDepositPollInterval(Duration.ofMillis(50));
        properties.setDepositWatchAddress(WATCH_ADDRESS);
        properties.setDepositStartBlock(20L);
        return properties;
    }

    private static ObjectProvider<Credentials> credentialsProvider() {
        return new StaticListableBeanFactory().getBeanProvider(Credentials.class);
    }

    private static RpcTestServer transferServer(String recipient, AtomicInteger logRequests) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        String log = transferLog(recipient);
        return RpcTestServer.start(exchange -> {
            JsonNode request = mapper.readTree(exchange.getRequestBody().readAllBytes());
            String method = request.path("method").asText();
            String result;
            switch (method) {
                case "eth_blockNumber" -> result = "\"0x14\"";
                case "eth_getLogs" -> {
                    logRequests.incrementAndGet();
                    result = "[" + log + "]";
                }
                case "eth_call" -> result = "\"0x" + "0".repeat(63) + "6\"";
                default -> result = "null";
            }
            RpcTestServer.respond(exchange, 200,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}");
        });
    }

    private static String transferLog(String recipient) {
        return """
                {"address":"%s","topics":["%s","%s","%s"],"data":"0x%064x",
                 "blockNumber":"0x14","transactionHash":"%s","transactionIndex":"0x0",
                 "blockHash":"0x%s","logIndex":"0x0","type":"0x0","removed":false}
                """.formatted(CONTRACT, TRANSFER_TOPIC, topic(OTHER_ADDRESS), topic(recipient),
                1_500_000L, TRANSACTION_HASH, "cd".repeat(32));
    }

    private static String topic(String address) {
        return "0x" + "0".repeat(24) + address.substring(2).toLowerCase(Locale.ROOT);
    }
}
