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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EvmSampleControllerTest {

    private final EvmProperties evmProperties = new EvmProperties();

    private final EvmClient evmClient = new EvmClient(noopWeb3j(), this.evmProperties);

    private final DemoProperties demoProperties = new DemoProperties();

    private final ChainProperties chainProperties = new ChainProperties();

    private int transferCalls;

    private int batchCalls;

    private UsdcService usdcService;

    private ChainServiceRegistry chainServiceRegistry;

    private EvmSampleController controller;

    @BeforeEach
    void setUp() {
        this.usdcService = new UsdcService(noopWeb3j(), this.evmClient, this.evmProperties,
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
        var signerProvider = new StaticListableBeanFactory().getBeanProvider(EvmTransactionSigner.class);
        this.chainServiceRegistry = new ChainServiceRegistry(this.evmClient, this.usdcService,
                this.evmProperties, signerProvider, this.chainProperties);
        this.controller = new EvmSampleController(this.chainServiceRegistry, signerProvider,
                this.demoProperties);
    }

    @AfterEach
    void tearDown() {
        this.chainServiceRegistry.destroy();
    }

    @Test
    void singleTransferAboveCapIsRejectedWithBadRequest() {
        this.demoProperties.setMaxTransferAmount(new BigDecimal("1"));

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> this.controller.transfer(new EvmSampleController.TransferRequest(
                        "0x1111111111111111111111111111111111111111", new BigDecimal("1.01"), null)));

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
                                "0x1111111111111111111111111111111111111111", new BigDecimal("0.5"), null),
                        new EvmSampleController.TransferRequest(
                                "0x2222222222222222222222222222222222222222", new BigDecimal("2"), null)),
                        null)));

        assertTrue(ex.getMessage().contains("transfers[1].amount"));
        assertEquals(0, this.batchCalls);
        assertBadRequest(ex);
    }

    @Test
    void zeroCapKeepsTransfersUnlimited() {
        EvmSampleController.BatchTransferResponse response = this.controller.batchTransfer(
                new EvmSampleController.BatchTransferRequest(List.of(
                        new EvmSampleController.TransferRequest(
                                "0x1111111111111111111111111111111111111111", new BigDecimal("1000000"),
                                null)),
                        null));

        assertTrue(response.results().isEmpty());
        assertEquals(1, this.batchCalls);
    }

    @Test
    void unknownChainIdIsRejectedWithBadRequest() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> this.controller.transfer(new EvmSampleController.TransferRequest(
                        "0x1111111111111111111111111111111111111111", new BigDecimal("0.5"), 999L)));

        assertTrue(ex.getMessage().contains("chainId 999 is not configured"));
        assertEquals(0, this.transferCalls);
        assertBadRequest(ex);
    }

    @Test
    void omittedOrDefaultChainIdUsesDefaultBeans() {
        assertSame(this.usdcService, this.chainServiceRegistry.resolve(null).usdcService());
        assertSame(this.usdcService,
                this.chainServiceRegistry.resolve(this.evmProperties.getChainId()).usdcService());
    }

    @Test
    void configuredChainIsResolvedAndCached() {
        ChainProperties.ChainPreset preset = new ChainProperties.ChainPreset();
        preset.setNetworkName("Etherlink Shadownet");
        preset.setRpcUrls(List.of("https://node.shadownet.etherlink.com"));
        preset.setUsdcContractAddress("0x064455f03b93bc1cDb8197F718aa055AE3115400");
        preset.setBuilderCode("");
        this.chainProperties.getChains().put(127823L, preset);

        ChainServiceRegistry.ChainServices first = this.chainServiceRegistry.resolve(127823L);
        ChainServiceRegistry.ChainServices second = this.chainServiceRegistry.resolve(127823L);

        assertSame(first, second);
        assertNotSame(this.usdcService, first.usdcService());
        assertEquals(127823L, first.chainId());
        assertEquals("Etherlink Shadownet", first.networkName());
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
