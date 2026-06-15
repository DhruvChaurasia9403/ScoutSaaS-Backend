package com.veloraa.ai.internal;

/** Maps an HTTP status from a provider into a short, human-readable failure reason. */
final class AiErrors {

    private AiErrors() {
    }

    static String describe(String provider, int status) {
        return switch (status) {
            case 429 -> provider + " is rate-limited / out of quota";
            case 401, 403 -> provider + " rejected the API key (invalid or no access)";
            case 400 -> provider + " rejected the request (model may be unavailable for this key)";
            default -> provider + " HTTP error " + status;
        };
    }
}
