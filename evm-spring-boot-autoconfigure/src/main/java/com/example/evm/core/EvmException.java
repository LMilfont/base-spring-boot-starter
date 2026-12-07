package com.example.evm.core;

/**
 * Runtime exception thrown when an EVM interaction fails.
 */
public class EvmException extends RuntimeException {

    public EvmException(String message) {
        super(message);
    }

    public EvmException(String message, Throwable cause) {
        super(message, cause);
    }
}
