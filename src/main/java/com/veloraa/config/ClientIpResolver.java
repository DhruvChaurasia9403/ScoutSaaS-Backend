package com.veloraa.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Resolves the real client IP behind a trusted reverse proxy WITHOUT trusting
 * client-supplied {@code X-Forwarded-For} values.
 *
 * <p>Why the naive {@code split(",")[0]} is unsafe: each proxy in the chain APPENDS the
 * address it received the connection from, so a request that reaches us as
 * {@code X-Forwarded-For: <spoofed>, <real-client>} has the attacker-controlled value on
 * the LEFT and the value our edge proxy actually observed on the RIGHT. Reading the
 * leftmost entry lets anyone forge an IP and bypass IP-keyed rate limiting / login
 * throttling. We instead read the entry our trusted proxy appended:
 * {@code index = parts.length - trustedProxyHops}.
 *
 * <p>{@code veloraa.net.trusted-proxy-hops}: the number of trusted proxies in front of the
 * app (1 for a single PaaS edge like Render — the default). Set to 0 when the app is
 * exposed directly (no proxy), which makes us ignore the header entirely and trust only
 * the TCP peer address.
 */
@Component
public class ClientIpResolver {

    private final int trustedProxyHops;

    ClientIpResolver(@Value("${veloraa.net.trusted-proxy-hops:1}") int trustedProxyHops) {
        this.trustedProxyHops = Math.max(0, trustedProxyHops);
    }

    /** The best-trustworthy client IP for this request. Never null. */
    public String resolve(HttpServletRequest request) {
        if (trustedProxyHops > 0) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] parts = forwarded.split(",");
                int index = parts.length - trustedProxyHops;
                if (index < 0) {
                    index = 0; // fewer hops than expected — take the oldest entry we have
                }
                String ip = parts[index].trim();
                if (!ip.isEmpty()) {
                    return ip;
                }
            }
        }
        return request.getRemoteAddr();
    }
}
