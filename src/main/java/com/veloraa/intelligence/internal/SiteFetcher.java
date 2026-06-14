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

    static {
        // Pin successful DNS results briefly so the SSRF guard's resolution is reused by
        // the HttpClient connection moments later. This closes the sub-second DNS-rebinding
        // (TOCTOU) window where a hostile resolver returns a public IP to the guard and a
        // private/metadata IP to the connect. A positive TTL is the secure default anyway.
        java.security.Security.setProperty("networkaddress.cache.ttl", "30");
        java.security.Security.setProperty("networkaddress.cache.negative.ttl", "10");
    }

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
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                throw AppException.validation("Could not resolve host: " + host);
            }
            // Reject the host if ANY resolved address is non-public, so a round-robin
            // record mixing a public and a private IP can't slip an internal hit through.
            for (InetAddress address : addresses) {
                if (isBlocked(address)) {
                    throw AppException.validation("Refusing to fetch a non-public address: " + host);
                }
            }
        } catch (java.net.UnknownHostException e) {
            throw AppException.validation("Could not resolve host: " + host);
        }
    }

    /**
     * True for anything that is not a publicly-routable unicast address. Covers the
     * JDK's built-in checks PLUS ranges they miss: IPv6 Unique-Local (fc00::/7, which
     * {@code isSiteLocalAddress} does NOT match — it only knows the deprecated
     * fec0::/10), IPv4 carrier-grade NAT (100.64.0.0/10), and IPv4-mapped IPv6 forms.
     */
    static boolean isBlocked(InetAddress address) {
        if (address.isLoopbackAddress() || address.isAnyLocalAddress()
                || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }
        byte[] b = address.getAddress();
        if (b.length == 16) {
            if (isIpv4Mapped(b)) {
                // ::ffff:a.b.c.d — unwrap and re-check the embedded IPv4.
                try {
                    return isBlocked(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (java.net.UnknownHostException e) {
                    return true;
                }
            }
            // IPv6 Unique Local Address fc00::/7 (first 7 bits 1111 110x).
            return (b[0] & 0xFE) == 0xFC;
        }
        if (b.length == 4) {
            int first = b[0] & 0xFF;
            int second = b[1] & 0xFF;
            // 100.64.0.0/10 — carrier-grade NAT, used internally by some providers.
            return first == 100 && second >= 64 && second <= 127;
        }
        return false;
    }

    private static boolean isIpv4Mapped(byte[] b) {
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF;
    }
}
