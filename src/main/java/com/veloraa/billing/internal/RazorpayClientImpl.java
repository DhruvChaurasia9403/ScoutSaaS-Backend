package com.veloraa.billing.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.veloraa.shared.error.AppException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.LinkedHashMap;
import java.util.Map;

/** Calls the Razorpay Orders API with HTTP Basic auth (key id : key secret). */
@Component
class RazorpayClientImpl implements RazorpayClient {

    private static final String ORDERS_URL = "https://api.razorpay.com/v1/orders";

    private final BillingProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient http = RestClient.create();

    RazorpayClientImpl(BillingProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public RazorpayOrder createOrder(long amountMinor, String currency, String receipt, Map<String, String> notes) {
        String keyId = properties.getRazorpay().getKeyId();
        String keySecret = properties.getRazorpay().getKeySecret();
        if (keyId == null || keyId.isBlank() || keySecret == null || keySecret.isBlank()) {
            throw AppException.upstream("Payments are not configured. Add your Razorpay API keys.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", amountMinor);
        body.put("currency", currency);
        body.put("receipt", receipt);
        body.put("notes", notes);
        try {
            String response = http.post().uri(ORDERS_URL)
                    .headers(h -> h.setBasicAuth(keyId, keySecret))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve().body(String.class);
            JsonNode json = objectMapper.readTree(response);
            String id = json.path("id").asText(null);
            if (id == null) {
                throw AppException.upstream("Razorpay did not return an order id.");
            }
            return new RazorpayOrder(id, json.path("amount").asLong(amountMinor),
                    json.path("currency").asText(currency));
        } catch (RestClientException e) {
            throw AppException.upstream("Could not create the Razorpay order: " + e.getMessage());
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw AppException.upstream("Could not parse the Razorpay order response.");
        }
    }
}
