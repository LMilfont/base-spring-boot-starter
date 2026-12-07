package com.example.evm.sample;

import com.example.evm.core.UsdcDepositConfirmedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Logs every confirmed USDC deposit published by the starter watcher.
 */
@Component
public class UsdcDepositLogListener {

    private static final Logger log = LoggerFactory.getLogger(UsdcDepositLogListener.class);

    @EventListener
    public void onDepositConfirmed(UsdcDepositConfirmedEvent event) {
        log.info("USDC deposit confirmed: {} USDC from {} to {} (tx {}, block {}, {} confirmation(s))",
                event.amount().toPlainString(), event.from(), event.to(), event.transactionHash(),
                event.blockNumber(), event.confirmations());
    }
}
