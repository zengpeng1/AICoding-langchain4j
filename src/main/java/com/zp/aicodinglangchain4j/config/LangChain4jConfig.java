package com.zp.aicodinglangchain4j.config;

import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiModelProperties.class)
public class LangChain4jConfig {

    @Value("${langchain4j.open-ai.chat-model.api-key}")
    private String apiKey;

    @Value("${langchain4j.open-ai.chat-model.base-url}")
    private String baseUrl;

    @Bean
    public OpenAiChatModel defaultChatModel() {
        return OpenAiChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName("glm-4-flash")
                .temperature(1.0)
                .maxTokens(65536)
                .build();
    }

    @Bean
    public OpenAiStreamingChatModel streamingChatModel() {
        return OpenAiStreamingChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName("glm-4-flash")
                .temperature(1.0)
                .maxTokens(65536)
                .build();
    }

    public OpenAiChatModel buildChatModelForModelId(String modelId) {
        return OpenAiChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(1.0)
                .maxTokens(65536)
                .build();
    }

    public OpenAiStreamingChatModel buildStreamingModelForModelId(String modelId) {
        return OpenAiStreamingChatModel.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .modelName(modelId)
                .temperature(1.0)
                .maxTokens(65536)
                .build();
    }
}
