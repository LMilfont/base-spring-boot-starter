package com.example.evm.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.example.evm.autoconfigure.EvmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.util.StringUtils;
import org.web3j.abi.FunctionReturnDecoder;
import org.web3j.abi.TypeReference;
import org.web3j.abi.datatypes.Type;
import org.web3j.abi.datatypes.generated.Uint256;
import org.web3j.crypto.Credentials;
import org.web3j.crypto.Hash;
import org.web3j.protocol.Web3j;
import org.web3j.protocol.core.DefaultBlockParameter;
import org.web3j.protocol.core.methods.request.EthFilter;
import org.web3j.protocol.core.methods.response.EthLog;
import org.web3j.protocol.core.methods.response.Log;
import org.web3j.utils.Numeric;

/**
 * Polls the USDC contract for incoming {@code Transfer} logs and publishes a
 * {@link UsdcDepositConfirmedEvent} once a transfer has the configured number
 * of confirmations.
 *
 * <p>The watcher runs on its own virtual thread and starts automatically with
 * the Spring context. It watches the configured wallet address, or
 * {@code web3.evm.deposit-watch-address} when set, and stays idle when neither
 * is available. Only logs at or after the start block are considered, so a
 * restart does not replay the whole chain.
 */
public class UsdcDepositWatcher implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(UsdcDepositWatcher.class);

    private static final String TRANSFER_TOPIC = Hash.sha3String("Transfer(address,address,uint256)");

    private static final BigInteger MAX_BLOCK_RANGE = BigInteger.valueOf(500);

    private static final int MAX_DELIVERED_KEYS = 10_000;

    private final Web3j web3j;

    private final EvmClient evmClient;

    private final UsdcService usdcService;

    private final EvmProperties properties;

    private final ApplicationEventPublisher eventPublisher;

    private final EvmTransactionSigner signer;

    private final Set<String> deliveredKeys = ConcurrentHashMap.newKeySet();

    private volatile boolean running;

    private volatile Thread worker;

    private volatile BigInteger lastScannedBlock;

    public UsdcDepositWatcher(Web3j web3j, EvmClient evmClient, UsdcService usdcService,
            EvmProperties properties, ApplicationEventPublisher eventPublisher,
            EvmTransactionSigner signer) {
        this.web3j = web3j;
        this.evmClient = evmClient;
        this.usdcService = usdcService;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.signer = signer;
    }

    /**
     * @deprecated inject an {@link EvmTransactionSigner} instead
     */
    @Deprecated
    public UsdcDepositWatcher(Web3j web3j, EvmClient evmClient, UsdcService usdcService,
            EvmProperties properties, ApplicationEventPublisher eventPublisher,
            ObjectProvider<Credentials> credentials) {
        this(web3j, evmClient, usdcService, properties, eventPublisher, adaptCredentials(credentials));
    }

    @Override
    public void start() {
        if (!this.running) {
            String watchAddress = resolveWatchAddress();
            if (watchAddress == null) {
                log.debug("USDC deposit watcher is idle: configure 'web3.evm.wallet-private-key' "
                        + "or 'web3.evm.deposit-watch-address', or provide an EvmTransactionSigner bean, "
                        + "to enable it");
                return;
            }
            if (!watchAddress.matches("0x[0-9a-fA-F]{40}")) {
                log.warn("USDC deposit watcher is disabled: '{}' is not a valid address", watchAddress);
                return;
            }
            this.running = true;
            this.worker = Thread.ofVirtual().name("usdc-deposit-watcher").start(() -> watch(watchAddress));
            log.info("USDC deposit watcher started for {} (poll interval {})", watchAddress,
                    pollInterval());
        }
    }

    @Override
    public void stop() {
        if (!this.running) {
            return;
        }
        this.running = false;
        Thread thread = this.worker;
        if (thread != null) {
            thread.interrupt();
            try {
                thread.join(Duration.ofSeconds(2).toMillis());
            }
            catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        log.info("USDC deposit watcher stopped");
    }

    @Override
    public boolean isRunning() {
        return this.running;
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    private void watch(String watchAddress) {
        try {
            BigInteger firstBlock = awaitInitialBlock();
            if (firstBlock == null) {
                return;
            }
            this.lastScannedBlock = firstBlock.subtract(BigInteger.ONE);
            log.info("Scanning USDC deposits from block {} on {}", firstBlock, this.properties.getNetworkName());
            while (this.running) {
                try {
                    scanOnce(watchAddress);
                }
                catch (RuntimeException ex) {
                    log.warn("USDC deposit scan failed: {}", ex.getMessage());
                }
                pause();
            }
        }
        catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        finally {
            if (this.running) {
                this.running = false;
            }
        }
    }

    private BigInteger awaitInitialBlock() throws InterruptedException {
        while (this.running) {
            try {
                Long configuredStart = this.properties.getDepositStartBlock();
                if (configuredStart != null) {
                    return BigInteger.valueOf(configuredStart);
                }
                BigInteger latest = this.evmClient.latestBlockNumber();
                int confirmations = Math.max(1, this.properties.getConfirmationsRequired());
                return latest.subtract(BigInteger.valueOf(confirmations - 1L)).max(BigInteger.ZERO);
            }
            catch (RuntimeException ex) {
                log.warn("Unable to read the latest block for the USDC deposit watcher: {}", ex.getMessage());
                pause();
            }
        }
        return null;
    }

    private void scanOnce(String watchAddress) {
        BigInteger latest = this.evmClient.latestBlockNumber();
        int requiredConfirmations = Math.max(1, this.properties.getConfirmationsRequired());
        BigInteger safeBlock = latest.subtract(BigInteger.valueOf(requiredConfirmations - 1L));
        if (safeBlock.compareTo(this.lastScannedBlock) <= 0) {
            return;
        }

        BigInteger fromBlock = this.lastScannedBlock.add(BigInteger.ONE);
        BigInteger toBlock = safeBlock.min(fromBlock.add(MAX_BLOCK_RANGE).subtract(BigInteger.ONE));

        EthFilter filter = new EthFilter(DefaultBlockParameter.valueOf(fromBlock),
                DefaultBlockParameter.valueOf(toBlock), this.properties.getUsdcContractAddress());
        filter.addSingleTopic(TRANSFER_TOPIC);
        filter.addNullTopic();
        filter.addOptionalTopics(addressTopic(watchAddress));

        EthLog response;
        try {
            response = RpcSupport.requireSuccess(this.web3j.ethGetLogs(filter).send(),
                    "scan USDC transfer logs");
        }
        catch (IOException ex) {
            throw new EvmException("Unable to scan USDC transfer logs", ex);
        }

        for (EthLog.LogResult<?> logResult : response.getLogs()) {
            Object value = logResult.get();
            if (value instanceof Log transferLog && !transferLog.isRemoved()) {
                handleLog(transferLog, latest, watchAddress);
            }
        }
        this.lastScannedBlock = toBlock;
    }

    private void handleLog(Log transferLog, BigInteger latest, String watchAddress) {
        List<String> topics = transferLog.getTopics();
        if (topics == null || topics.size() < 3 || !TRANSFER_TOPIC.equalsIgnoreCase(topics.get(0))) {
            return;
        }
        String from = addressFromTopic(topics.get(1));
        String to = addressFromTopic(topics.get(2));
        if (!watchAddress.equalsIgnoreCase(to)) {
            return;
        }

        BigInteger amountRaw = decodeAmount(transferLog.getData());
        int decimals = this.usdcService.decimals();
        BigDecimal amount = new BigDecimal(amountRaw).movePointLeft(decimals);

        String key = transferLog.getTransactionHash() + "#" + transferLog.getLogIndexRaw();
        if (this.deliveredKeys.size() >= MAX_DELIVERED_KEYS) {
            this.deliveredKeys.clear();
        }
        if (!this.deliveredKeys.add(key)) {
            return;
        }

        BigInteger confirmations = latest.subtract(transferLog.getBlockNumber()).add(BigInteger.ONE);

        UsdcDepositConfirmedEvent event = new UsdcDepositConfirmedEvent(transferLog.getTransactionHash(), from,
                to, amount, amountRaw, decimals, this.properties.getUsdcContractAddress(),
                transferLog.getBlockNumber(), confirmations.intValueExact());
        try {
            this.eventPublisher.publishEvent(event);
        }
        catch (RuntimeException ex) {
            log.warn("USDC deposit listener failed for transaction {}: {}", transferLog.getTransactionHash(),
                    ex.getMessage());
        }
    }

    private String resolveWatchAddress() {
        if (StringUtils.hasText(this.properties.getDepositWatchAddress())) {
            return this.properties.getDepositWatchAddress().trim();
        }
        EvmTransactionSigner currentSigner = this.signer;
        return (currentSigner != null) ? currentSigner.getAddress() : null;
    }

    private static EvmTransactionSigner adaptCredentials(ObjectProvider<Credentials> credentials) {
        Credentials signer = credentials.getIfAvailable();
        return (signer != null) ? new LocalPrivateKeyTransactionSigner(signer) : null;
    }

    private void pause() throws InterruptedException {
        Thread.sleep(pollInterval().toMillis());
    }

    private Duration pollInterval() {
        Duration configured = this.properties.getDepositPollInterval();
        Duration interval = (configured != null) ? configured : Duration.ofSeconds(5);
        return (interval.compareTo(Duration.ofMillis(50)) < 0) ? Duration.ofMillis(50) : interval;
    }

    private static String addressTopic(String address) {
        return Numeric.toHexStringWithPrefixZeroPadded(new BigInteger(address.substring(2), 16), 64);
    }

    private static String addressFromTopic(String topic) {
        return "0x" + topic.substring(topic.length() - 40);
    }

    private static BigInteger decodeAmount(String data) {
        Type decoded = FunctionReturnDecoder.decodeIndexedValue(data, new TypeReference<Uint256>() {
        });
        if (!(decoded instanceof Uint256 value)) {
            throw new EvmException("Unable to decode the USDC transfer amount");
        }
        return value.getValue();
    }
}
