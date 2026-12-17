package com.sfit.exception;

public class TryOnProviderException extends RuntimeException {
    public TryOnProviderException(String message) {
        super(message);
    }

    public TryOnProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
