package com.veloraa.ai.internal;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the OpenAI-compatible providers (OpenAI, xAI Grok, Perplexity), which all
 * share {@link OpenAiChatProvider} differing only by endpoint, key and model. Gemini and
 * Claude have their own component classes.
 */
@Configuration
class AiProvidersConfig {

    @Bean
    AiProvider openAiProvider(AiProperties props, ObjectMapper objectMapper) {
        return new OpenAiChatProvider("openai", "OpenAI", props.getOpenai(), true,
                props.getTimeout(), props.getMaxOutputTokens(), objectMapper);
    }

    @Bean
    AiProvider grokProvider(AiProperties props, ObjectMapper objectMapper) {
        return new OpenAiChatProvider("grok", "Grok", props.getGrok(), true,
                props.getTimeout(), props.getMaxOutputTokens(), objectMapper);
    }

    @Bean
    AiProvider perplexityProvider(AiProperties props, ObjectMapper objectMapper) {
        // Perplexity's chat API rejects response_format json_object; rely on the prompt instead.
        return new OpenAiChatProvider("perplexity", "Perplexity", props.getPerplexity(), false,
                props.getTimeout(), props.getMaxOutputTokens(), objectMapper);
    }
}
