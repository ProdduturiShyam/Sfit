package com.sfit.exception;

public class GenerationLimitExceededException extends RuntimeException {

    private final long retryAfterSeconds;

    public GenerationLimitExceededException(long retryAfterSeconds) {
        super("You have used all 3 generations. Try again after the five-minute cooldown.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
