package com.veloraa.ai.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Binds {@code veloraa.ai.*}: shared call settings plus one credential block per
 * provider. Providers are attempted in {@link #getOrder() order}; only those with an
 * API key actually run, so the failover degrades gracefully to whatever keys exist.
 */
@ConfigurationProperties(prefix = "veloraa.ai")
public class AiProperties {

    /** Failover order. Each AI call tries these in turn, skipping unconfigured ones.
     *  Both providers are OpenAI-compatible; OpenRouter is primary (cheap open models),
     *  Groq is the fast fallback. */
    private List<String> order = List.of("openrouter", "groq");
    private Duration timeout = Duration.ofSeconds(45);
    private int maxOutputTokens = 2048;

    private Provider openrouter = provider("deepseek/deepseek-chat", "https://openrouter.ai/api/v1");
    private Provider groq = provider("llama-3.3-70b-versatile", "https://api.groq.com/openai/v1");

    private static Provider provider(String model, String baseUrl) {
        Provider p = new Provider();
        p.setModel(model);
        p.setBaseUrl(baseUrl);
        return p;
    }

    public List<String> getOrder() { return order; }
    public void setOrder(List<String> order) { this.order = order; }
    public Duration getTimeout() { return timeout; }
    public void setTimeout(Duration timeout) { this.timeout = timeout; }
    public int getMaxOutputTokens() { return maxOutputTokens; }
    public void setMaxOutputTokens(int maxOutputTokens) { this.maxOutputTokens = maxOutputTokens; }

    public Provider getOpenrouter() { return openrouter; }
    public void setOpenrouter(Provider openrouter) { this.openrouter = openrouter; }
    public Provider getGroq() { return groq; }
    public void setGroq(Provider groq) { this.groq = groq; }

    /** Per-provider credentials. A blank API key disables the provider. */
    public static class Provider {
        private String apiKey;
        private String model;
        private String baseUrl;

        public boolean isConfigured() { return apiKey != null && !apiKey.isBlank(); }
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    }
}
