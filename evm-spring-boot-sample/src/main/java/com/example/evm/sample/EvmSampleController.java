package com.example.evm.sample;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

import com.example.evm.core.BatchTransferResult;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.UsdcTransferItem;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "USDC", description = "Balance queries and USDC transfers. Balance queries are read-only; "
        + "transfers require a configured wallet private key or an EvmTransactionSigner bean.")
public class EvmSampleController {

    private final ChainServiceRegistry chainServices;

    private final ObjectProvider<EvmTransactionSigner> signer;

    private final DemoProperties demoProperties;

    public EvmSampleController(ChainServiceRegistry chainServices,
            ObjectProvider<EvmTransactionSigner> signer, DemoProperties demoProperties) {
        this.chainServices = chainServices;
        this.signer = signer;
        this.demoProperties = demoProperties;
    }

    @Operation(summary = "Read native and USDC balances", description = """
            Read-only operation: it never signs or broadcasts a transaction.

            When 'address' is omitted, the configured wallet address is used. That requires a wallet
            private key or an EvmTransactionSigner bean. When no wallet is configured, pass 'address'
            explicitly.

            When 'chainId' is omitted or equals 'web3.evm.chain-id', the default network is used.
            Otherwise it must match a preset under 'app.chains'; an unknown chain id returns 400 Bad
            Request. RPC endpoints always come from server-side configuration.""")
    @GetMapping("/balance")
    public BalanceResponse balance(
            @Parameter(description = "Address to query. Optional; defaults to the configured wallet address.",
                    example = "0x0000000000000000000000000000000000000000")
            @RequestParam(required = false) String address,
            @Parameter(description = "Optional chain id configured under 'app.chains'. Defaults to "
                    + "'web3.evm.chain-id'.", example = "84532")
            @RequestParam(required = false) Long chainId) {
        ChainServiceRegistry.ChainServices chain = this.chainServices.resolve(chainId);
        String owner = StringUtils.hasText(address) ? address : walletAddress();
        if (!owner.matches("0x[0-9a-fA-F]{40}")) {
            throw new IllegalArgumentException("address must be a 0x-prefixed 20-byte hex address");
        }
        chain.evmClient().verifyChainId();
        return new BalanceResponse(owner, chain.networkName(), chain.chainId(),
                chain.evmClient().balanceEther(owner), chain.usdcService().formattedBalanceOf(owner));
    }

    @Operation(summary = "Send a single USDC transfer", description = """
            Wallet-configured mode only: requires 'web3.evm.wallet-private-key' or an
            EvmTransactionSigner bean.

            The optional 'chainId' field selects a preset under 'app.chains' (or the default network
            when omitted); an unknown chain id returns 400 Bad Request. RPC endpoints always come
            from server-side configuration.

            The transfer calldata carries the configured ERC-8021 Base Builder Code suffix
            ('bc_i6e6kxyz' by default) and the call waits for the configured number of confirmations.
            On a public demo, 'app.demo.max-transfer-amount' can cap each transfer and return 400
            Bad Request when it is exceeded.""")
    @PostMapping("/transfer")
    public TransferResponse transfer(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Recipient address, human-readable USDC amount, and optional chain id.",
                    required = true)
            @RequestBody TransferRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("A JSON body with 'to' and 'amount' is required");
        }
        validateTransferAmount("amount", request.amount());
        ChainServiceRegistry.ChainServices chain = this.chainServices.resolve(request.chainId());
        TransactionReceipt receipt = chain.usdcService().transfer(request.to(), request.amount());
        return new TransferResponse(receipt.getTransactionHash(), receipt.getBlockNumber(), receipt.getStatus());
    }

    @Operation(summary = "Send a guarded batch of USDC transfers", description = """
            Wallet-configured mode only: requires 'web3.evm.wallet-private-key' or an
            EvmTransactionSigner bean.

            The optional top-level 'chainId' field selects a preset under 'app.chains' (or the
            default network when omitted); an unknown chain id returns 400 Bad Request. The whole
            batch runs on the selected chain and RPC endpoints always come from server-side
            configuration.

            Before signing, the batch is rejected when it exceeds 'web3.evm.max-batch-size'
            (default 50), when the estimated total gas fee exceeds
            'web3.evm.max-batch-gas-fee-eth' (default 0.01 ETH), or when the wallet cannot cover
            that fee. The pending nonce is fetched once and incremented locally for a gap-free
            sequence, each transfer carries the ERC-8021 Base Builder Code suffix, and receipts
            are confirmed concurrently on Java 21 virtual threads. On a public demo,
            'app.demo.max-transfer-amount' can cap each batch item and return 400 Bad Request
            when it is exceeded.""")
    @PostMapping("/transfer/batch")
    public BatchTransferResponse batchTransfer(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    description = "Transfers to send and an optional chain id. The number of items is "
                            + "limited by 'web3.evm.max-batch-size'.",
                    required = true)
            @RequestBody BatchTransferRequest request) {
        if (request == null || request.transfers() == null) {
            throw new IllegalArgumentException("A JSON body with a 'transfers' array is required");
        }
        List<UsdcTransferItem> items = new ArrayList<>(request.transfers().size());
        for (int index = 0; index < request.transfers().size(); index++) {
            TransferRequest transfer = request.transfers().get(index);
            if (transfer != null) {
                validateTransferAmount("transfers[%d].amount".formatted(index), transfer.amount());
            }
            items.add((transfer != null) ? new UsdcTransferItem(transfer.to(), transfer.amount()) : null);
        }
        ChainServiceRegistry.ChainServices chain = this.chainServices.resolve(request.chainId());
        List<BatchTransferResultResponse> results = chain.usdcService().batchTransfer(items).stream()
                .map(BatchTransferResultResponse::from)
                .toList();
        return new BatchTransferResponse(results);
    }

    private void validateTransferAmount(String field, BigDecimal amount) {
        if (!this.demoProperties.isTransferCapEnabled() || amount == null) {
            return;
        }
        BigDecimal maxTransferAmount = this.demoProperties.getMaxTransferAmount();
        if (amount.compareTo(maxTransferAmount) > 0) {
            throw new IllegalArgumentException(("%s is %s USDC, which exceeds the public demo cap of %s USDC "
                    + "per transfer (app.demo.max-transfer-amount / APP_DEMO_MAX_TRANSFER_AMOUNT)")
                    .formatted(field, amount.toPlainString(), maxTransferAmount.toPlainString()));
        }
    }

    private String walletAddress() {
        EvmTransactionSigner currentSigner = this.signer.getIfAvailable();
        if (currentSigner == null) {
            throw new IllegalStateException("No wallet configured: pass ?address=0x... or set "
                    + "WEB3_EVM_WALLET_PRIVATE_KEY, or register an EvmTransactionSigner bean");
        }
        return currentSigner.getAddress();
    }

    @Schema(description = "Native and USDC balances for an address.")
    public record BalanceResponse(
            @Schema(description = "Address whose balances were read.",
                    example = "0x0000000000000000000000000000000000000000")
            String address,
            @Schema(description = "Configured EVM network name.", example = "base-sepolia")
            String network,
            @Schema(description = "EVM chain id.", example = "84532")
            long chainId,
            @Schema(description = "Native coin balance, in ETH.", example = "0.0042")
            BigDecimal nativeBalance,
            @Schema(description = "USDC balance scaled to the token decimals.", example = "12.500000")
            BigDecimal usdcBalance) {
    }

    @Schema(description = "Single USDC transfer request.")
    public record TransferRequest(
            @Schema(description = "Recipient address.", example = "0x0000000000000000000000000000000000000000")
            String to,
            @Schema(description = "Human-readable USDC amount. Must be positive and respect the token decimals.",
                    example = "0.5")
            BigDecimal amount,
            @Schema(description = "Optional chain id configured under 'app.chains'. Defaults to "
                    + "'web3.evm.chain-id'; an unknown chain id returns 400 Bad Request.",
                    example = "84532")
            Long chainId) {
    }

    @Schema(description = "Result of a single USDC transfer.")
    public record TransferResponse(
            @Schema(description = "Hash of the mined transaction.", example = "0xabc123")
            String transactionHash,
            @Schema(description = "Block number that included the transaction.", example = "12345678")
            BigInteger blockNumber,
            @Schema(description = "Receipt status: 0x1 for success.", example = "0x1")
            String status) {
    }

    @Schema(description = "Batch of USDC transfers. The number of items is limited by "
            + "'web3.evm.max-batch-size' (default 50).")
    public record BatchTransferRequest(
            @Schema(description = "Transfers to send, in order. Must contain at least one item.")
            List<TransferRequest> transfers,
            @Schema(description = "Optional chain id configured under 'app.chains'. Defaults to "
                    + "'web3.evm.chain-id'; an unknown chain id returns 400 Bad Request.",
                    example = "84532")
            Long chainId) {
    }

    @Schema(description = "One result per input transfer.")
    public record BatchTransferResponse(
            @Schema(description = "Results in the same order as the input transfers.")
            List<BatchTransferResultResponse> results) {
    }

    @Schema(description = "Outcome of one transfer in a batch.")
    public record BatchTransferResultResponse(
            @Schema(description = "Recipient address.", example = "0x1111111111111111111111111111111111111111")
            String to,
            @Schema(description = "Human-readable USDC amount.", example = "1.25")
            BigDecimal amount,
            @Schema(description = "Transaction hash, or null when the transfer was not broadcast.",
                    example = "0xabc123")
            String transactionHash,
            @Schema(description = "Block number of the confirmed receipt, or null when confirmation failed.",
                    example = "12345678")
            BigInteger blockNumber,
            @Schema(description = "Receipt status: 0x1 for success, 0x0 for a revert.", example = "0x1")
            String status,
            @Schema(description = "Whether the transfer was mined successfully.", example = "true")
            boolean success,
            @Schema(description = "Failure description, or null on success.")
            String error) {

        static BatchTransferResultResponse from(BatchTransferResult result) {
            return new BatchTransferResultResponse(result.recipient(), result.amount(), result.transactionHash(),
                    result.blockNumber(), result.status(), result.success(), result.error());
        }
    }
}
