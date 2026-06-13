package com.veloraa.ai.api;

/**
 * Shared Gemini wrapper used by any module that needs LLM generation (analysis,
 * outreach, proposals, ...). Behind an interface so callers can be tested without
 * real API calls. (Token-cost accounting, caps, and a circuit breaker - the
 * "aicost" concerns - are layered on here in a later step.)
 */
public interface GeminiClient {

    /** Send a prompt in JSON mode and return the model's raw JSON text. */
    String generateJson(String prompt);

    /** The model id used, for recording on generated artifacts. */
    String model();
}
