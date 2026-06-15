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

    /** Failover order. Each AI call tries these in turn, skipping unconfigured ones. */
    private List<String> order = List.of("gemini", "openai", "claude", "grok", "perplexity");
    private Duration timeout = Duration.ofSeconds(45);
    private int maxOutputTokens = 2048;

    private Provider gemini = provider("gemini-2.0-flash", "https://generativelanguage.googleapis.com/v1beta");
    private Provider openai = provider("gpt-4o-mini", "https://api.openai.com/v1");
    private Provider claude = provider("claude-3-5-haiku-latest", "https://api.anthropic.com/v1");
    private Provider grok = provider("grok-2-latest", "https://api.x.ai/v1");
    private Provider perplexity = provider("sonar", "https://api.perplexity.ai");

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

    public Provider getGemini() { return gemini; }
    public void setGemini(Provider gemini) { this.gemini = gemini; }
    public Provider getOpenai() { return openai; }
    public void setOpenai(Provider openai) { this.openai = openai; }
    public Provider getClaude() { return claude; }
    public void setClaude(Provider claude) { this.claude = claude; }
    public Provider getGrok() { return grok; }
    public void setGrok(Provider grok) { this.grok = grok; }
    public Provider getPerplexity() { return perplexity; }
    public void setPerplexity(Provider perplexity) { this.perplexity = perplexity; }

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
