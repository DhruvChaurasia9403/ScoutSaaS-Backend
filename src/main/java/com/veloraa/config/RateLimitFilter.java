package com.veloraa.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Per-client request caps (fixed one-minute window) that run before the security chain.
 * Two buckets keyed by the trusted client IP (see {@link ClientIpResolver}):
 * <ul>
 *   <li>a coarse global cap on everything (a blunt DoS / abuse guard), and</li>
 *   <li>a much tighter cap on the unauthenticated auth endpoints (login / register /
 *       password reset / verification) to blunt credential-stuffing and enumeration,
 *       on top of the per-account lockout.</li>
 * </ul>
 * In-memory and per-instance (swap to a shared store like Redis when we run multiple
 * instances). The client key is the proxy-verified IP, never a raw X-Forwarded-For value.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_TRACKED_CLIENTS = 50_000;
    private static final String AUTH_PATH_PREFIX = "/api/v1/auth/";

    private final int requestsPerMinute;
    private final int authRequestsPerMinute;
    private final ClientIpResolver clientIp;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    RateLimitFilter(@Value("${veloraa.ratelimit.requests-per-minute:120}") int requestsPerMinute,
                    @Value("${veloraa.ratelimit.auth-requests-per-minute:20}") int authRequestsPerMinute,
                    ClientIpResolver clientIp,
                    ObjectMapper objectMapper) {
        this.requestsPerMinute = requestsPerMinute;
        this.authRequestsPerMinute = authRequestsPerMinute;
        this.clientIp = clientIp;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        long minute = Instant.now().getEpochSecond() / 60;
        if (windows.size() > MAX_TRACKED_CLIENTS) {
            windows.clear(); // crude memory bound; fine until there's a shared store
        }
        String ip = clientIp.resolve(request);
        boolean authSensitive = isAuthSensitive(request);

        // Auth endpoints get their own stricter bucket (distinct key) AND still count toward
        // the global cap, so a flood of login attempts trips the tight limit first.
        if (authSensitive && over(minute, "auth:" + ip, authRequestsPerMinute)) {
            writeTooManyRequests(response);
            return;
        }
        if (over(minute, ip, requestsPerMinute)) {
            writeTooManyRequests(response);
            return;
        }
        filterChain.doFilter(request, response);
    }

    /** Increment this minute's counter for {@code key} and report whether it exceeds {@code limit}. */
    private boolean over(long minute, String key, int limit) {
        Window window = windows.compute(key, (k, existing) -> {
            if (existing == null || existing.minute != minute) {
                return new Window(minute, new AtomicInteger(1));
            }
            existing.count.incrementAndGet();
            return existing;
        });
        return window.count.get() > limit;
    }

    private static boolean isAuthSensitive(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI() != null
                && request.getRequestURI().startsWith(AUTH_PATH_PREFIX);
    }

    private void writeTooManyRequests(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setContentType("application/problem+json");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "https://docs.veloraa.dev/errors/rate-limited");
        body.put("title", "Too many requests");
        body.put("status", 429);
        body.put("code", "RATE_LIMITED");
        body.put("detail", "Rate limit exceeded. Please slow down and retry shortly.");
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private record Window(long minute, AtomicInteger count) {
    }
}
