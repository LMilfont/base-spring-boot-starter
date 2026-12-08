package com.example.evm.sample;

import java.math.BigDecimal;
import java.math.BigInteger;

import com.example.evm.autoconfigure.EvmProperties;
import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.UsdcService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.web3j.protocol.core.methods.response.TransactionReceipt;

/**
 * Demonstrates the starter with a small HTTP API.
 */
@RestController
public class EvmSampleController {

    private final EvmClient evmClient;

    private final UsdcService usdcService;

    private final EvmProperties properties;

    private final ObjectProvider<EvmTransactionSigner> signer;

    public EvmSampleController(EvmClient evmClient, UsdcService usdcService, EvmProperties properties,
            ObjectProvider<EvmTransactionSigner> signer) {
        this.evmClient = evmClient;
        this.usdcService = usdcService;
        this.properties = properties;
        this.signer = signer;
    }

    @GetMapping("/balance")
    public BalanceResponse balance(@RequestParam(required = false) String address) {
        String owner = StringUtils.hasText(address) ? address : walletAddress();
        if (!owner.matches("0x[0-9a-fA-F]{40}")) {
            throw new IllegalArgumentException("address must be a 0x-prefixed 20-byte hex address");
        }
        this.evmClient.verifyChainId();
        return new BalanceResponse(owner, this.properties.getNetworkName(), this.properties.getChainId(),
                this.evmClient.balanceEther(owner), this.usdcService.formattedBalanceOf(owner));
    }

    @PostMapping("/transfer")
    public TransferResponse transfer(@RequestBody TransferRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("A JSON body with 'to' and 'amount' is required");
        }
        TransactionReceipt receipt = this.usdcService.transfer(request.to(), request.amount());
        return new TransferResponse(receipt.getTransactionHash(), receipt.getBlockNumber(), receipt.getStatus());
    }

    private String walletAddress() {
        EvmTransactionSigner currentSigner = this.signer.getIfAvailable();
        if (currentSigner == null) {
            throw new IllegalStateException("No wallet configured: pass ?address=0x... or set "
                    + "WEB3_EVM_WALLET_PRIVATE_KEY, or register an EvmTransactionSigner bean");
        }
        return currentSigner.getAddress();
    }

    public record BalanceResponse(String address, String network, long chainId, BigDecimal nativeBalance,
            BigDecimal usdcBalance) {
    }

    public record TransferRequest(String to, BigDecimal amount) {
    }

    public record TransferResponse(String transactionHash, BigInteger blockNumber, String status) {
    }
}
