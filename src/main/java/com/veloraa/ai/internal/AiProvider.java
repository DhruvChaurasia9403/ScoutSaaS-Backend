package com.veloraa.ai.internal;

/**
 * One LLM backend the failover client can try. Implementations must NOT touch the
 * network in their constructor (so the app starts even with no/blank keys).
 */
interface AiProvider {

    /** Stable key matching the failover order ("gemini", "openai", "claude", "grok", "perplexity"). */
    String name();

    /** True once an API key is present — unconfigured providers are skipped, never tried. */
    boolean isConfigured();

    /** The model id this provider calls, recorded on generated artifacts. */
    String model();

    /** Generate JSON text, or throw {@link AiProviderException} on any failure so the next provider is tried. */
    String generateJson(String prompt);
}
