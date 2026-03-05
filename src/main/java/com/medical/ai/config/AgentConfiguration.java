package com.medical.ai.config;

import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * AI Agent Configuration
 * 
 * <p>Configures LangChain4j components for AI Agent functionality including:
 * <ul>
 *   <li>Chat language models (GPT-4)</li>
 *   <li>Embedding models for vector generation</li>
 *   <li>Agent tools and safety guardrails</li>
 * </ul>
 * 
 * @author Medical AI Team
 */
@Configuration
public class AgentConfiguration {

    @Value("${ai.agent.langchain4j.openai.api-key}")
    private String openAiApiKey;

    @Value("${ai.agent.langchain4j.openai.model-name:gpt-4}")
    private String modelName;

    @Value("${ai.agent.langchain4j.openai.temperature:0.7}")
    private Double temperature;

    @Value("${ai.agent.langchain4j.openai.max-tokens:2000}")
    private Integer maxTokens;

    @Value("${ai.agent.langchain4j.openai.timeout:60000}")
    private Long timeout;

    /**
     * Configure OpenAI Chat Language Model
     */
    @Bean
    public ChatLanguageModel chatLanguageModel() {
        return OpenAiChatModel.builder()
                .apiKey(openAiApiKey)
                .modelName(modelName)
                .temperature(temperature)
                .maxTokens(maxTokens)
                .timeout(Duration.ofMillis(timeout))
                .logRequests(true)
                .logResponses(true)
                .build();
    }

    /**
     * Configure OpenAI Embedding Model
     */
    @Bean
    public EmbeddingModel embeddingModel() {
        return OpenAiEmbeddingModel.builder()
                .apiKey(openAiApiKey)
                .modelName("text-embedding-ada-002")
                .timeout(Duration.ofMillis(timeout))
                .build();
    }
}
