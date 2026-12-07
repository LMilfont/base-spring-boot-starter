package com.example.evm.core;

import org.web3j.protocol.core.Response;

/**
 * Small helpers shared by the EVM services.
 */
final class RpcSupport {

    private RpcSupport() {
    }

    static <T extends Response<?>> T requireSuccess(T response, String action) {
        if (response.hasError()) {
            throw new EvmException("Unable to %s: %s".formatted(action, response.getError().getMessage()));
        }
        return response;
    }
}
