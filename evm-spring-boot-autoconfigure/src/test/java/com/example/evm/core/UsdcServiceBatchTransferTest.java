package com.example.evm.core;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import com.example.evm.autoconfigure.EvmProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.TransactionDecoder;
import org.web3j.protocol.Web3j;
import org.web3j.utils.Numeric;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsdcServiceBatchTransferTest {

    private static final String CONTRACT = "0x036CbD53842c5426634e7929541eC2318f3dCF7e";

    private static final String RECIPIENT_A = "0x1111111111111111111111111111111111111111";

    private static final String RECIPIENT_B = "0x2222222222222222222222222222222222222222";

    private static final String RECIPIENT_C = "0x3333333333333333333333333333333333333333";

    @Test
    void signsAndBroadcastsWithGapFreeNonces() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            harness.nonceHex = "0x5";
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                List<BatchTransferResult> results = usdc.batchTransfer(List.of(
                        new UsdcTransferItem(RECIPIENT_A, new BigDecimal("1.5")),
                        new UsdcTransferItem(RECIPIENT_B, new BigDecimal("2")),
                        new UsdcTransferItem(RECIPIENT_C, new BigDecimal("0.25"))));

                assertThat(results).hasSize(3);
                assertThat(results).allMatch(BatchTransferResult::isSuccess);
                assertThat(results).extracting(BatchTransferResult::transactionHash).doesNotHaveDuplicates();
                assertThat(harness.transactionCountRequests).hasValue(1);
                assertThat(harness.sendRequests).hasValue(3);

                List<RawTransaction> decoded = harness.signedTransactions.stream()
                        .map(TransactionDecoder::decode)
                        .toList();
                assertThat(decoded).extracting(RawTransaction::getNonce)
                        .containsExactly(BigInteger.valueOf(5), BigInteger.valueOf(6), BigInteger.valueOf(7));
                assertThat(decoded).extracting(RawTransaction::getGasPrice)
                        .containsOnly(BigInteger.valueOf(1_000_000_000L));
                assertThat(decoded).allSatisfy(
                        transaction -> assertThat(transaction.getTo()).isEqualToIgnoringCase(CONTRACT));
                assertThat(decoded).extracting(RawTransaction::getValue).containsOnly(BigInteger.ZERO);
                assertThat(decoded).allSatisfy(
                        transaction -> assertThat(transaction.getData()).contains(Erc8021Attribution.MARKER));
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void rejectsBatchLargerThanConfiguredMaximum() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 2, "1");

                assertThatThrownBy(() -> usdc.batchTransfer(List.of(
                        new UsdcTransferItem(RECIPIENT_A, BigDecimal.ONE),
                        new UsdcTransferItem(RECIPIENT_B, BigDecimal.ONE),
                        new UsdcTransferItem(RECIPIENT_C, BigDecimal.ONE))))
                        .isInstanceOf(EvmException.class)
                        .hasMessageContaining("maximum batch size of 2");
                assertThat(harness.server.requests()).isZero();
                assertThat(harness.sendRequests).hasValue(0);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void gasFeeCircuitBreakerBlocksExpensiveL1GasBeforeSigningAnything() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            harness.gasPriceHex = "0x174876e800"; // 100 gwei
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                assertThatThrownBy(() -> usdc.batchTransfer(List.of(
                        new UsdcTransferItem(RECIPIENT_A, BigDecimal.ONE),
                        new UsdcTransferItem(RECIPIENT_B, BigDecimal.ONE))))
                        .isInstanceOf(EvmException.class)
                        .hasMessageContaining("circuit breaker")
                        .hasMessageContaining("0.024")
                        .hasMessageContaining("0.01");
                assertThat(harness.sendRequests).hasValue(0);
                assertThat(harness.balanceRequests).hasValue(0);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void rejectsBatchWhenWalletCannotCoverTheEstimatedGasFee() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            harness.balanceHex = "0x1";
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                assertThatThrownBy(() -> usdc.batchTransfer(List.of(
                        new UsdcTransferItem(RECIPIENT_A, BigDecimal.ONE))))
                        .isInstanceOf(EvmException.class)
                        .hasMessageContaining("batch gas fee")
                        .hasMessageContaining("Fund the wallet");
                assertThat(harness.sendRequests).hasValue(0);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void estimatesTheBatchGasFeeFromTheCurrentGasPrice() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                // 2 transfers * 120_000 gas * 1 gwei = 0.00024 ETH
                assertThat(usdc.estimateBatchGasFeeEth(2)).isEqualByComparingTo("0.00024");
                assertThat(usdc.estimateBatchGasFeeEth(0)).isEqualByComparingTo("0");
                assertThatThrownBy(() -> usdc.estimateBatchGasFeeEth(-1))
                        .isInstanceOf(IllegalArgumentException.class);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void reportsRevertedTransfersAsFailedResults() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            harness.receiptStatusHex = "0x0";
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                List<BatchTransferResult> results = usdc.batchTransfer(List.of(
                        new UsdcTransferItem(RECIPIENT_A, BigDecimal.ONE)));

                assertThat(results).hasSize(1);
                BatchTransferResult result = results.get(0);
                assertThat(result.isSuccess()).isFalse();
                assertThat(result.status()).isEqualTo("0x0");
                assertThat(result.error()).contains("reverted");
                assertThat(result.transactionHash()).isNotBlank();
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void rejectsAnEmptyBatch() throws Exception {
        Credentials signer = credentials();
        try (BatchRpcHarness harness = new BatchRpcHarness(signer.getAddress());
                FailoverHttpService service = new FailoverHttpService(List.of(harness.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, harness, signer, 50, "0.01");

                assertThatThrownBy(() -> usdc.batchTransfer(List.of()))
                        .isInstanceOf(IllegalArgumentException.class)
                        .hasMessageContaining("at least one transfer");
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    private static Credentials credentials() throws Exception {
        ECKeyPair keyPair = Keys.createEcKeyPair();
        return Credentials.create(keyPair);
    }

    private static UsdcService usdcService(Web3j web3j, BatchRpcHarness harness, Credentials signer,
            int maxBatchSize, String maxBatchGasFeeEth) {
        EvmProperties properties = new EvmProperties();
        properties.setRpcUrls(List.of(harness.url()));
        properties.setRpcTimeout(Duration.ofSeconds(2));
        properties.setConfirmationsRequired(1);
        properties.setMaxBatchSize(maxBatchSize);
        properties.setMaxBatchGasFeeEth(new BigDecimal(maxBatchGasFeeEth));
        EvmClient evmClient = new EvmClient(web3j, properties);
        return new UsdcService(web3j, evmClient, properties, new LocalPrivateKeyTransactionSigner(signer));
    }

    /**
     * Local JSON-RPC server that records every signed transaction and returns a
     * receipt for each hash it issued.
     */
    private static final class BatchRpcHarness implements AutoCloseable {

        private final RpcTestServer server;

        private final String from;

        private final AtomicInteger transactionCountRequests = new AtomicInteger();

        private final AtomicInteger sendRequests = new AtomicInteger();

        private final AtomicInteger balanceRequests = new AtomicInteger();

        private final AtomicInteger hashCounter = new AtomicInteger();

        private final List<String> signedTransactions = Collections.synchronizedList(new ArrayList<>());

        private volatile String nonceHex = "0x0";

        private volatile String gasPriceHex = "0x3b9aca00"; // 1 gwei

        private volatile String estimateGasHex = "0x186a0"; // 100_000

        private volatile String balanceHex = "0x" + "f".repeat(64);

        private volatile String receiptStatusHex = "0x1";

        private BatchRpcHarness(String from) throws Exception {
            this.from = from;
            this.server = RpcTestServer.start(exchange -> {
                ObjectMapper mapper = new ObjectMapper();
                JsonNode request = mapper.readTree(exchange.getRequestBody().readAllBytes());
                String method = request.path("method").asText();
                String result;
                switch (method) {
                    case "eth_chainId" -> result = "\"0x14a34\"";
                    case "eth_getTransactionCount" -> {
                        this.transactionCountRequests.incrementAndGet();
                        result = "\"" + this.nonceHex + "\"";
                    }
                    case "eth_gasPrice" -> result = "\"" + this.gasPriceHex + "\"";
                    case "eth_estimateGas" -> result = "\"" + this.estimateGasHex + "\"";
                    case "eth_getBalance" -> {
                        this.balanceRequests.incrementAndGet();
                        result = "\"" + this.balanceHex + "\"";
                    }
                    case "eth_sendRawTransaction" -> {
                        this.sendRequests.incrementAndGet();
                        String signed = request.path("params").get(0).asText();
                        String hash = Numeric.toHexStringWithPrefixZeroPadded(
                                BigInteger.valueOf(this.hashCounter.incrementAndGet()), 64);
                        this.signedTransactions.add(signed);
                        result = "\"" + hash + "\"";
                    }
                    case "eth_getTransactionReceipt" -> {
                        String hash = request.path("params").get(0).asText();
                        result = receipt(hash);
                    }
                    case "eth_blockNumber" -> result = "\"0x14\"";
                    case "eth_call" -> result = "\"0x" + "0".repeat(63) + "6\"";
                    default -> result = "null";
                }
                RpcTestServer.respond(exchange, 200,
                        "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}");
            });
        }

        private String receipt(String transactionHash) {
            return """
                    {"transactionHash":"%s","transactionIndex":"0x0","blockHash":"0x%s",
                     "blockNumber":"0x14","from":"%s","to":"%s","cumulativeGasUsed":"0x5208",
                     "gasUsed":"0x5208","contractAddress":null,"logs":[],"logsBloom":"0x%s",
                     "status":"%s","type":"0x0","effectiveGasPrice":"0x3b9aca00"}
                    """.formatted(transactionHash, "11".repeat(32), this.from, CONTRACT,
                    "00".repeat(256), this.receiptStatusHex);
        }

        private String url() {
            return this.server.url();
        }

        @Override
        public void close() {
            this.server.close();
        }
    }
}
