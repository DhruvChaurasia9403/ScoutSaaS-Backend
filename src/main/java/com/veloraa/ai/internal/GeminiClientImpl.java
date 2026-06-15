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
import org.springframework.web.client.RestClientResponseException;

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
        } catch (RestClientResponseException e) {
            throw mapHttpError(e.getStatusCode().value());
        } catch (RestClientException e) {
            throw AppException.upstream("Could not reach the AI service. Please try again shortly.");
        }

        return extractText(raw);
    }

    /** Turn a Gemini HTTP error into a clean, user-facing message (no raw JSON dumps). */
    private AppException mapHttpError(int status) {
        return switch (status) {
            case 429 -> AppException.upstream(
                    "AI analysis is rate-limited right now (Gemini quota reached). Please wait a minute and try again. "
                    + "If it keeps happening, the API key's free-tier quota is exhausted — use a key with billing enabled.");
            case 401, 403 -> AppException.upstream(
                    "The AI service rejected the request — the Gemini API key is invalid or has no access to model " + model() + ".");
            case 400 -> AppException.upstream(
                    "Gemini rejected the request (model " + model() + "). That model may be unavailable for this API key.");
            default -> AppException.upstream("AI service error (HTTP " + status + "). Please try again shortly.");
        };
    }

    private String extractText(String raw) {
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
