package com.veloraa.ai.internal;

import com.veloraa.ai.api.GeminiClient;
import com.veloraa.shared.error.AppException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The single AI entry point used across the app (analysis, outreach, proposals). Tries the
 * configured providers in {@code veloraa.ai.order}, skipping any without a key, and falls
 * through to the next whenever one errors (quota, outage, bad key). The model that actually
 * served the most recent call on this thread is exposed via {@link #model()} for usage
 * records — safe because each caller invokes {@code generateJson} then {@code model()}
 * back-to-back on the same request thread.
 *
 * <p>The {@code GeminiClient} interface name is kept for source/test compatibility; this is
 * no longer Gemini-specific.
 */
@Primary
@Component
class FailoverGeminiClient implements GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(FailoverGeminiClient.class);

    private final List<String> order;
    private final Map<String, AiProvider> byName = new LinkedHashMap<>();
    private final ThreadLocal<String> lastModel = ThreadLocal.withInitial(() -> "ai");

    FailoverGeminiClient(List<AiProvider> providers, AiProperties props) {
        this.order = props.getOrder();
        for (AiProvider provider : providers) {
            byName.put(provider.name(), provider);
        }
    }

    @Override
    public String generateJson(String prompt) {
        List<AiProvider> candidates = new ArrayList<>();
        for (String name : order) {
            AiProvider provider = byName.get(name);
            if (provider != null && provider.isConfigured()) {
                candidates.add(provider);
            }
        }
        if (candidates.isEmpty()) {
            throw AppException.upstream(
                    "No AI provider is configured. Add an API key for Gemini, OpenAI, Claude, Grok, or Perplexity.");
        }

        List<String> failures = new ArrayList<>();
        for (AiProvider provider : candidates) {
            try {
                String json = provider.generateJson(prompt);
                lastModel.set(provider.model());
                if (!failures.isEmpty()) {
                    log.info("AI failover: '{}' succeeded after [{}] failed", provider.name(), String.join(", ", failures));
                }
                return json;
            } catch (RuntimeException e) {
                log.warn("AI provider '{}' failed, trying next: {}", provider.name(), e.getMessage());
                failures.add(provider.name() + " (" + e.getMessage() + ")");
            }
        }
        throw AppException.upstream(candidates.size() == 1
                ? "AI request failed — " + failures.get(0)
                : "All AI providers failed — " + String.join("; ", failures) + ". Please try again shortly.");
    }

    @Override
    public String model() {
        return lastModel.get();
    }
}
