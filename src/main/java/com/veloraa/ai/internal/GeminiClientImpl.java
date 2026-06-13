package com.veloraa.ai.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.ai.api.GeminiClient;
import com.veloraa.shared.error.AppException;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Map;

/**
 * Calls Gemini's generateContent endpoint in JSON mode. The API key is sent via
 * the {@code x-goog-api-key} header (works for current and newer key formats).
 */
@Component
class GeminiClientImpl implements GeminiClient {

    private final AiProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient http;

    GeminiClientImpl(AiProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((int) properties.getGemini().getTimeout().toMillis());
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public String model() {
        return properties.getGemini().getModel();
    }

    @Override
    public String generateJson(String prompt) {
        String apiKey = properties.getGemini().getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw AppException.upstream("Gemini is not configured (missing API key).");
        }

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.3,
                        "maxOutputTokens", properties.getGemini().getMaxOutputTokens()));

        String raw;
        try {
            raw = http.post()
                    .uri(properties.getGemini().getBaseUrl() + "/models/" + model() + ":generateContent")
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw AppException.upstream("Gemini request failed: " + e.getMessage());
        }

        try {
            JsonNode text = objectMapper.readTree(raw)
                    .path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (text.isMissingNode() || text.asText().isBlank()) {
                throw AppException.upstream("Gemini returned no usable content.");
            }
            return text.asText();
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not read Gemini response.");
        }
    }
}
