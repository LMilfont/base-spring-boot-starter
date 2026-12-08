package com.example.evm.sample;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.example.evm.autoconfigure.EvmProperties;
import com.example.evm.core.EvmClient;
import com.example.evm.core.EvmException;
import com.example.evm.core.EvmTransactionSigner;
import com.example.evm.core.UsdcService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Prints a short status report for the configured network and wallet.
 */
@Component
public class EvmSampleRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(EvmSampleRunner.class);

    private final EvmClient evmClient;

    private final UsdcService usdcService;

    private final EvmProperties properties;

    private final ObjectProvider<EvmTransactionSigner> signer;

    public EvmSampleRunner(EvmClient evmClient, UsdcService usdcService, EvmProperties properties,
            ObjectProvider<EvmTransactionSigner> signer) {
        this.evmClient = evmClient;
        this.usdcService = usdcService;
        this.properties = properties;
        this.signer = signer;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Configured network: {} (chain id {})", this.properties.getNetworkName(),
                this.properties.getChainId());
        log.info("Configured RPC endpoints: {}", this.properties.getRpcUrls().size());
        try {
            this.evmClient.verifyChainId();
            log.info("Connected to chain id {} at block {}", this.evmClient.chainId(),
                    this.evmClient.latestBlockNumber());
            log.info("USDC contract: {}", this.usdcService.contractAddress());

            EvmTransactionSigner currentSigner = this.signer.getIfAvailable();
            if (currentSigner == null) {
                log.info("No wallet configured. GET /balance?address=0x... works read-only; "
                        + "set WEB3_EVM_WALLET_PRIVATE_KEY or register an EvmTransactionSigner bean "
                        + "to enable POST /transfer and deposit watching.");
                return;
            }
            String address = currentSigner.getAddress();
            log.info("Wallet address: {}", address);
            log.info("Native balance: {} ETH", format(this.evmClient.balanceEther(address)));
            log.info("USDC balance: {} USDC", format(this.usdcService.formattedBalanceOf(address)));
        }
        catch (EvmException ex) {
            log.warn("EVM sample could not complete: {}", ex.getMessage());
        }
    }

    private static String format(BigDecimal value) {
        return value.setScale(6, RoundingMode.HALF_UP).toPlainString();
    }
}
