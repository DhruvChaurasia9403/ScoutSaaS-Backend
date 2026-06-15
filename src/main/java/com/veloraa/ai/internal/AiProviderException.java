package com.veloraa.ai.internal;

/** A single provider's failure — caught by the failover client so it can try the next provider. */
class AiProviderException extends RuntimeException {

    AiProviderException(String message) {
        super(message);
    }

    AiProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
