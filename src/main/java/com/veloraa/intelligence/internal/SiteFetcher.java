package com.veloraa.intelligence.internal;

import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

/**
 * Fetches a lead's website with an SSRF guard. Redirects are followed manually so
 * EVERY hop is re-checked against the guard (auto-follow could be bounced to an
 * internal address like a cloud metadata endpoint).
 */
@Component
class SiteFetcher {

    private static final Logger log = LoggerFactory.getLogger(SiteFetcher.class);
    private static final int MAX_REDIRECTS = 3;

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    record FetchResult(boolean reachable, int status, String finalUrl, String body, boolean https) {
        static FetchResult unreachable() {
            return new FetchResult(false, 0, null, null, false);
        }
    }

    FetchResult fetch(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return FetchResult.unreachable();
        }
        URI uri = normalize(rawUrl);
        try {
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                if (uri == null || uri.getScheme() == null
                        || !(uri.getScheme().equals("http") || uri.getScheme().equals("https"))
                        || uri.getHost() == null) {
                    return FetchResult.unreachable();
                }
                guardAgainstSsrf(uri.getHost());

                HttpResponse<String> response = client.send(
                        HttpRequest.newBuilder(uri)
                                .timeout(Duration.ofSeconds(8))
                                .header("User-Agent", "VeloraaBot/1.0 (+https://veloraa.dev)")
                                .GET()
                                .build(),
                        HttpResponse.BodyHandlers.ofString());

                int status = response.statusCode();
                if (status >= 300 && status < 400) {
                    Optional<String> location = response.headers().firstValue("location");
                    if (location.isEmpty()) {
                        break;
                    }
                    uri = uri.resolve(location.get()); // re-guarded on next loop iteration
                    continue;
                }
                boolean https = "https".equals(uri.getScheme());
                return new FetchResult(true, status, uri.toString(), response.body(), https);
            }
        } catch (AppException e) {
            throw e; // SSRF guard rejection - surface it
        } catch (Exception e) {
            log.info("Site fetch failed for {}: {}", rawUrl, e.getMessage());
        }
        return FetchResult.unreachable();
    }

    private static URI normalize(String rawUrl) {
        String candidate = rawUrl.trim();
        if (!candidate.matches("(?i)^https?://.*")) {
            candidate = "https://" + candidate; // OSM sometimes stores bare hosts
        }
        try {
            return URI.create(candidate);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void guardAgainstSsrf(String host) {
        try {
            for (InetAddress address : InetAddress.getAllByName(host)) {
                if (address.isLoopbackAddress() || address.isAnyLocalAddress()
                        || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                        || address.isMulticastAddress()) {
                    throw AppException.validation("Refusing to fetch a non-public address: " + host);
                }
            }
        } catch (java.net.UnknownHostException e) {
            throw AppException.validation("Could not resolve host: " + host);
        }
    }
}
