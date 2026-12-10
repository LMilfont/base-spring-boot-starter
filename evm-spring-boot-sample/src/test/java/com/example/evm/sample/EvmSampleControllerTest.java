package com.example.evm.sample;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.example.evm.autoconfigure.EvmProperties;
import com.example.evm.core.BatchTransferResult;
import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.UsdcService;
import com.example.evm.core.UsdcTransferItem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvmSampleControllerTest {

    private final EvmProperties evmProperties = new EvmProperties();

    private final EvmClient evmClient = new EvmClient(noopWeb3j(), this.evmProperties);

    private final DemoProperties demoProperties = new DemoProperties();

    private int transferCalls;

    private int batchCalls;

    private EvmSampleController controller;

    @BeforeEach
    void setUp() {
        UsdcService usdcService = new UsdcService(noopWeb3j(), this.evmClient, this.evmProperties,
                (EvmTransactionSigner) null) {
            @Override
            public TransactionReceipt transfer(String recipient, BigDecimal amount) {
                EvmSampleControllerTest.this.transferCalls++;
                throw new AssertionError("transfer must not be called");
            }

            @Override
            public List<BatchTransferResult> batchTransfer(List<UsdcTransferItem> transfers) {
                EvmSampleControllerTest.this.batchCalls++;
                return List.of();
            }
        };
        this.controller = new EvmSampleController(this.evmClient, usdcService, this.evmProperties,
                new StaticListableBeanFactory().getBeanProvider(EvmTransactionSigner.class),
                this.demoProperties);
    }

    @Test
    void singleTransferAboveCapIsRejectedWithBadRequest() {
        this.demoProperties.setMaxTransferAmount(new BigDecimal("1"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> this.controller.transfer(new EvmSampleController.TransferRequest(
                        "0x1111111111111111111111111111111111111111", new BigDecimal("1.01"))));

        assertTrue(ex.getMessage().contains("exceeds the public demo cap"));
        assertEquals(0, this.transferCalls);
        assertBadRequest(ex);
    }

    @Test
    void batchItemAboveCapIsRejectedWithBadRequest() {
        this.demoProperties.setMaxTransferAmount(new BigDecimal("1"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> this.controller.batchTransfer(new EvmSampleController.BatchTransferRequest(List.of(
                        new EvmSampleController.TransferRequest(
                                "0x1111111111111111111111111111111111111111", new BigDecimal("0.5")),
                        new EvmSampleController.TransferRequest(
                                "0x2222222222222222222222222222222222222222", new BigDecimal("2"))))));

        assertTrue(ex.getMessage().contains("transfers[1].amount"));
        assertEquals(0, this.batchCalls);
        assertBadRequest(ex);
    }

    @Test
    void zeroCapKeepsTransfersUnlimited() {
        EvmSampleController.BatchTransferResponse response = this.controller.batchTransfer(
                new EvmSampleController.BatchTransferRequest(List.of(
                        new EvmSampleController.TransferRequest(
                                "0x1111111111111111111111111111111111111111", new BigDecimal("1000000")))));

        assertTrue(response.results().isEmpty());
        assertEquals(1, this.batchCalls);
    }

    private static void assertBadRequest(IllegalArgumentException ex) {
        ResponseEntity<Map<String, String>> response = new ApiExceptionHandler().badRequest(ex);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    private static Web3j noopWeb3j() {
        return (Web3j) Proxy.newProxyInstance(Web3j.class.getClassLoader(), new Class<?>[] { Web3j.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "toString" -> "noop";
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == args[0];
                    default -> null;
                });
    }
}
