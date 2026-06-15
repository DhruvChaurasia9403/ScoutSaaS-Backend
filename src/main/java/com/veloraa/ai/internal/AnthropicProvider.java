package com.veloraa.ai.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;

/** Anthropic Claude (Messages API). Key via {@code x-api-key} + the {@code anthropic-version} header. */
@Component
class AnthropicProvider implements AiProvider {

    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final RestClient http;

    AnthropicProvider(AiProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) props.getTimeout().toMillis());
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override public String name() { return "claude"; }
    @Override public boolean isConfigured() { return props.getClaude().isConfigured(); }
    @Override public String model() { return props.getClaude().getModel(); }

    @Override
    public String generateJson(String prompt) {
        AiProperties.Provider cfg = props.getClaude();
        // Claude has no JSON mode; the prompts already instruct "return only JSON", and the
        // callers retry once with a stricter instruction, so plain text generation is fine.
        Map<String, Object> body = Map.of(
                "model", cfg.getModel(),
                "max_tokens", props.getMaxOutputTokens(),
                "temperature", 0.3,
                "messages", List.of(Map.of("role", "user", "content", prompt)));
        String raw;
        try {
            raw = http.post()
                    .uri(cfg.getBaseUrl() + "/messages")
                    .header("x-api-key", cfg.getApiKey())
                    .header("anthropic-version", "2023-06-01")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new AiProviderException(AiErrors.describe("Claude", e.getStatusCode().value()), e);
        } catch (RestClientException e) {
            throw new AiProviderException("Claude unreachable", e);
        }

        JsonNode text;
        try {
            text = objectMapper.readTree(raw).path("content").path(0).path("text");
        } catch (Exception e) {
            throw new AiProviderException("Claude sent an unreadable response", e);
        }
        if (text.isMissingNode() || text.asText().isBlank()) {
            throw new AiProviderException("Claude returned no content");
        }
        return text.asText();
    }
}
