package com.veloraa.ai.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the OpenAI-compatible AI providers — OpenRouter (primary, cheap open models
 * like DeepSeek) and Groq (fast fallback) — which share {@link OpenAiChatProvider},
 * differing only by endpoint, key and model. Both support response_format json_object.
 */
@Configuration
class AiProvidersConfig {

    @Bean
    AiProvider openRouterProvider(AiProperties props, ObjectMapper objectMapper) {
        return new OpenAiChatProvider("openrouter", "OpenRouter", props.getOpenrouter(), true,
                props.getTimeout(), props.getMaxOutputTokens(), objectMapper);
    }

    @Bean
    AiProvider groqProvider(AiProperties props, ObjectMapper objectMapper) {
        return new OpenAiChatProvider("groq", "Groq", props.getGroq(), true,
                props.getTimeout(), props.getMaxOutputTokens(), objectMapper);
    }
}
