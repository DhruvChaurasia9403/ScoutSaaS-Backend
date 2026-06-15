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

/** Google Gemini (generateContent, native JSON mode). Key sent via the {@code x-goog-api-key} header. */
@Component
class GeminiProvider implements AiProvider {

    private final AiProperties props;
    private final ObjectMapper objectMapper;
    private final RestClient http;

    GeminiProvider(AiProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) props.getTimeout().toMillis());
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override public String name() { return "gemini"; }
    @Override public boolean isConfigured() { return props.getGemini().isConfigured(); }
    @Override public String model() { return props.getGemini().getModel(); }

    @Override
    public String generateJson(String prompt) {
        AiProperties.Provider cfg = props.getGemini();
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.3,
                        "maxOutputTokens", props.getMaxOutputTokens()));
        String raw;
        try {
            raw = http.post()
                    .uri(cfg.getBaseUrl() + "/models/" + cfg.getModel() + ":generateContent")
                    .header("x-goog-api-key", cfg.getApiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new AiProviderException(AiErrors.describe("Gemini", e.getStatusCode().value()), e);
        } catch (RestClientException e) {
            throw new AiProviderException("Gemini unreachable", e);
        }

        JsonNode text;
        try {
            text = objectMapper.readTree(raw)
                    .path("candidates").path(0).path("content").path("parts").path(0).path("text");
        } catch (Exception e) {
            throw new AiProviderException("Gemini sent an unreadable response", e);
        }
        if (text.isMissingNode() || text.asText().isBlank()) {
            throw new AiProviderException("Gemini returned no content");
        }
        return text.asText();
    }
}
