package com.veloraa.auth.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * City-level IP geolocation via a configurable HTTPS provider (ipapi.co-shaped by
 * default). Returns empty when disabled, for blank/private addresses, or on any
 * failure — never throws, so it can't disturb the login path.
 */
@Component
class HttpIpGeolocator implements IpGeolocator {

    private static final Logger log = LoggerFactory.getLogger(HttpIpGeolocator.class);

    private final GeoIpProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    HttpIpGeolocator(GeoIpProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<GeoLocation> locate(String ip) {
        if (!properties.isEnabled() || ip == null || ip.isBlank() || isPrivate(ip)) {
            return Optional.empty();
        }
        try {
            URI uri = URI.create(properties.getUrlTemplate().replace("{ip}", ip.trim()));
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "VeloraaBot/1.0")
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                return Optional.empty();
            }
            JsonNode root = objectMapper.readTree(response.body());
            if (root.path("error").asBoolean(false)) {
                return Optional.empty();
            }
            JsonNode lat = root.get("latitude");
            JsonNode lng = root.get("longitude");
            if (lat == null || lng == null || !lat.isNumber() || !lng.isNumber()) {
                return Optional.empty();
            }
            String city = root.path("city").asText(null);
            String country = root.path("country_name").asText(root.path("country").asText(null));
            return Optional.of(new GeoLocation(city, country, lat.asDouble(), lng.asDouble()));
        } catch (Exception e) {
            log.debug("IP geolocation failed for {}: {}", ip, e.toString());
            return Optional.empty();
        }
    }

    /** Skip addresses that obviously won't geolocate (loopback, RFC1918, link-local, IPv6 local). */
    private static boolean isPrivate(String ip) {
        String value = ip.trim();
        return value.startsWith("127.") || value.startsWith("10.") || value.startsWith("192.168.")
                || value.startsWith("169.254.") || value.equals("0.0.0.0")
                || value.startsWith("::1") || value.startsWith("fc") || value.startsWith("fd")
                || value.startsWith("fe80")
                || value.matches("^172\\.(1[6-9]|2[0-9]|3[0-1])\\..*");
    }
}
