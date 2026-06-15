package com.veloraa.ai.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI-style {@code /chat/completions} backend — shared by OpenAI, xAI (Grok) and
 * Perplexity, which speak the same wire format with different base URLs, keys and models.
 * {@code jsonMode} toggles {@code response_format: json_object} (OpenAI/xAI support it,
 * Perplexity does not — there we rely on the prompt's "return only JSON" instruction).
 */
class OpenAiChatProvider implements AiProvider {

    private final String name;
    private final String label;
    private final AiProperties.Provider cfg;
    private final boolean jsonMode;
    private final int maxTokens;
    private final ObjectMapper objectMapper;
    private final RestClient http;

    OpenAiChatProvider(String name, String label, AiProperties.Provider cfg, boolean jsonMode,
                       Duration timeout, int maxTokens, ObjectMapper objectMapper) {
        this.name = name;
        this.label = label;
        this.cfg = cfg;
        this.jsonMode = jsonMode;
        this.maxTokens = maxTokens;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) timeout.toMillis());
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override public String name() { return name; }
    @Override public boolean isConfigured() { return cfg.isConfigured(); }
    @Override public String model() { return cfg.getModel(); }

    @Override
    public String generateJson(String prompt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", cfg.getModel());
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        body.put("temperature", 0.3);
        body.put("max_tokens", maxTokens);
        if (jsonMode) {
            body.put("response_format", Map.of("type", "json_object"));
        }

        String raw;
        try {
            raw = http.post()
                    .uri(cfg.getBaseUrl() + "/chat/completions")
                    .header("Authorization", "Bearer " + cfg.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new AiProviderException(AiErrors.describe(label, e.getStatusCode().value()), e);
        } catch (RestClientException e) {
            throw new AiProviderException(label + " unreachable", e);
        }

        JsonNode content;
        try {
            content = objectMapper.readTree(raw).path("choices").path(0).path("message").path("content");
        } catch (Exception e) {
            throw new AiProviderException(label + " sent an unreadable response", e);
        }
        if (content.isMissingNode() || content.asText().isBlank()) {
            throw new AiProviderException(label + " returned no content");
        }
        return content.asText();
    }
}
