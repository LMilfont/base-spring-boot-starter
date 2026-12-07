package com.example.evm.core;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.example.evm.autoconfigure.EvmProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.web3j.abi.FunctionEncoder;
import org.web3j.abi.datatypes.Address;
import org.web3j.abi.datatypes.Function;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.ECKeyPair;
import org.web3j.crypto.Keys;
import org.web3j.crypto.RawTransaction;
import org.web3j.crypto.TransactionDecoder;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.TransactionReceipt;
import org.web3j.utils.Numeric;

import static org.assertj.core.api.Assertions.assertThat;

class UsdcServiceTest {

    private static final String CONTRACT = "0x036CbD53842c5426634e7929541eC2318f3dCF7e";

    private static final String RECIPIENT = "0x1111111111111111111111111111111111111111";

    private static final String TRANSACTION_HASH = "0x" + "ab".repeat(32);

    private static final String DEFAULT_CODE_SUFFIX = "62635f693665366b78797a" + "0b" + "00"
            + "80218021802180218021802180218021";

    @Test
    void signsTransfersWithTheDefaultBuilderCodeSuffix() throws Exception {
        AtomicReference<String> signedTransaction = new AtomicReference<>();
        AtomicReference<String> estimatedData = new AtomicReference<>();
        Credentials signer = credentials();

        try (RpcTestServer server = transferServer(signer.getAddress(), signedTransaction, estimatedData);
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, server.url(), signer, null);

                TransactionReceipt receipt = usdc.transfer(RECIPIENT, new BigDecimal("1.5"));

                assertThat(receipt.getStatus()).isEqualTo("0x1");
                String signedData = Numeric.cleanHexPrefix(decodedData(signedTransaction));
                assertThat(signedData).isEqualTo(
                        Numeric.cleanHexPrefix(transferData() + DEFAULT_CODE_SUFFIX));
                assertThat(Numeric.cleanHexPrefix(estimatedData.get())).isEqualTo(signedData);
            }
            finally {
                web3j.shutdown();
            }
        }
    }

    @Test
    void sendsUnmodifiedCalldataWhenTheBuilderCodeIsEmpty() throws Exception {
        AtomicReference<String> signedTransaction = new AtomicReference<>();
        AtomicReference<String> estimatedData = new AtomicReference<>();
        Credentials signer = credentials();

        try (RpcTestServer server = transferServer(signer.getAddress(), signedTransaction, estimatedData);
                FailoverHttpService service = new FailoverHttpService(List.of(server.url()),
                        Duration.ofSeconds(2))) {
            Web3j web3j = Web3j.build(service);
            try {
                UsdcService usdc = usdcService(web3j, server.url(), signer, "");

                usdc.transfer(RECIPIENT, new BigDecimal("1.5"));

                String signedData = Numeric.cleanHexPrefix(decodedData(signedTransaction));
                assertThat(signedData).isEqualTo(Numeric.cleanHexPrefix(transferData()));
                assertThat(signedData).doesNotContain(Erc8021Attribution.MARKER);
                assertThat(Numeric.cleanHexPrefix(estimatedData.get())).isEqualTo(signedData);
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

    private static UsdcService usdcService(Web3j web3j, String rpcUrl, Credentials signer, String builderCode) {
        EvmProperties properties = new EvmProperties();
        properties.setRpcUrls(List.of(rpcUrl));
        properties.setRpcTimeout(Duration.ofSeconds(2));
        properties.setConfirmationsRequired(1);
        if (builderCode != null) {
            properties.setBuilderCode(builderCode);
        }
        EvmClient evmClient = new EvmClient(web3j, properties);
        return new UsdcService(web3j, evmClient, properties, credentialsProvider(signer));
    }

    private static ObjectProvider<Credentials> credentialsProvider(Credentials signer) {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        factory.addBean("credentials", signer);
        return factory.getBeanProvider(Credentials.class);
    }

    private static String decodedData(AtomicReference<String> signedTransaction) {
        RawTransaction decoded = TransactionDecoder.decode(signedTransaction.get());
        return decoded.getData();
    }

    private static String transferData() {
        return FunctionEncoder.encode(new Function("transfer",
                List.of(new Address(RECIPIENT), new Uint256(BigInteger.valueOf(1_500_000L))), List.of()));
    }

    private static RpcTestServer transferServer(String from, AtomicReference<String> signedTransaction,
            AtomicReference<String> estimatedData) throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        return RpcTestServer.start(exchange -> {
            JsonNode request = mapper.readTree(exchange.getRequestBody().readAllBytes());
            String method = request.path("method").asText();
            String result;
            switch (method) {
                case "eth_chainId" -> result = "\"0x14a34\"";
                case "eth_getTransactionCount" -> result = "\"0x0\"";
                case "eth_gasPrice" -> result = "\"0x3b9aca00\"";
                case "eth_estimateGas" -> {
                    estimatedData.set(request.path("params").get(0).path("data").asText());
                    result = "\"0x186a0\"";
                }
                case "eth_sendRawTransaction" -> {
                    signedTransaction.set(request.path("params").get(0).asText());
                    result = "\"" + TRANSACTION_HASH + "\"";
                }
                case "eth_getTransactionReceipt" -> result = receipt(from);
                case "eth_blockNumber" -> result = "\"0x14\"";
                case "eth_call" -> result = "\"0x" + "0".repeat(63) + "6\"";
                default -> result = "null";
            }
            RpcTestServer.respond(exchange, 200,
                    "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":" + result + "}");
        });
    }

    private static String receipt(String from) {
        return """
                {"transactionHash":"%s","transactionIndex":"0x0","blockHash":"0x%s",
                 "blockNumber":"0x14","from":"%s","to":"%s","cumulativeGasUsed":"0x5208",
                 "gasUsed":"0x5208","contractAddress":null,"logs":[],"logsBloom":"0x%s",
                 "status":"0x1","type":"0x0","effectiveGasPrice":"0x3b9aca00"}
                """.formatted(TRANSACTION_HASH, "11".repeat(32), from, CONTRACT, "00".repeat(256));
    }
}
