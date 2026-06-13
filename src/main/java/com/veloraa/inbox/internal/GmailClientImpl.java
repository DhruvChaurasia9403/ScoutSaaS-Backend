package com.veloraa.inbox.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.shared.error.AppException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Calls Google's token endpoint (refresh) and the Gmail send + read endpoints. */
@Component
class GmailClientImpl implements GmailClient {

    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String SEND_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages/send";
    private static final String THREAD_URL = "https://gmail.googleapis.com/gmail/v1/users/me/threads/";
    private static final Pattern ANGLE_EMAIL = Pattern.compile("<([^>]+)>");

    private final GmailProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient http = RestClient.create();

    GmailClientImpl(GmailProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public RefreshedToken refresh(String refreshToken) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.getClientId());
        form.add("client_secret", properties.getClientSecret());
        form.add("refresh_token", refreshToken);
        form.add("grant_type", "refresh_token");
        try {
            String body = http.post().uri(TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(String.class);
            JsonNode json = objectMapper.readTree(body);
            String accessToken = json.path("access_token").asText(null);
            long expiresIn = json.path("expires_in").asLong(3600);
            if (accessToken == null) {
                throw AppException.upstream("Gmail token refresh returned no access token.");
            }
            return new RefreshedToken(accessToken, Instant.now().plusSeconds(expiresIn));
        } catch (RestClientException e) {
            throw AppException.upstream("Gmail token refresh failed: " + e.getMessage());
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not parse Gmail token refresh response.");
        }
    }

    @Override
    public SentMessage sendMessage(String accessToken, String fromEmail, String toEmail, String subject, String body) {
        String mime = "From: " + fromEmail + "\r\n"
                + "To: " + toEmail + "\r\n"
                + "Subject: " + (subject == null ? "" : subject) + "\r\n"
                + "Content-Type: text/plain; charset=UTF-8\r\n\r\n"
                + body;
        String raw = Base64.getUrlEncoder().encodeToString(mime.getBytes(StandardCharsets.UTF_8));
        try {
            String response = http.post().uri(SEND_URL)
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("raw", raw))
                    .retrieve().body(String.class);
            JsonNode json = objectMapper.readTree(response);
            String id = json.path("id").asText(null);
            if (id == null) {
                throw AppException.upstream("Gmail send returned no message id.");
            }
            return new SentMessage(id, json.path("threadId").asText(null));
        } catch (RestClientException e) {
            throw AppException.upstream("Gmail send failed: " + e.getMessage());
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not parse Gmail send response.");
        }
    }

    @Override
    public List<InboundMessage> threadInboundMessages(String accessToken, String ownerEmail, String threadId) {
        try {
            String response = http.get()
                    .uri(THREAD_URL + threadId + "?format=metadata&metadataHeaders=From")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve().body(String.class);
            JsonNode messages = objectMapper.readTree(response).path("messages");
            List<InboundMessage> inbound = new ArrayList<>();
            for (JsonNode message : messages) {
                String from = headerValue(message, "From");
                String fromEmail = extractEmail(from);
                if (fromEmail == null || fromEmail.equalsIgnoreCase(ownerEmail)) {
                    continue; // our own outgoing message in the thread
                }
                long internalMs = message.path("internalDate").asLong(0);
                inbound.add(new InboundMessage(fromEmail,
                        internalMs > 0 ? Instant.ofEpochMilli(internalMs) : Instant.now(),
                        message.path("snippet").asText("")));
            }
            return inbound;
        } catch (RestClientException e) {
            throw AppException.upstream("Gmail thread read failed: " + e.getMessage());
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not parse Gmail thread response.");
        }
    }

    private static String headerValue(JsonNode message, String name) {
        for (JsonNode header : message.path("payload").path("headers")) {
            if (name.equalsIgnoreCase(header.path("name").asText())) {
                return header.path("value").asText(null);
            }
        }
        return null;
    }

    /** Pull the bare address out of a "Name <addr@x>" (or already-bare) From header. */
    private static String extractEmail(String fromHeader) {
        if (fromHeader == null || fromHeader.isBlank()) {
            return null;
        }
        Matcher matcher = ANGLE_EMAIL.matcher(fromHeader);
        return (matcher.find() ? matcher.group(1) : fromHeader).trim();
    }
}
