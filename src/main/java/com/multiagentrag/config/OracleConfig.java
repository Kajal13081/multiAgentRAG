package com.multiagentrag.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.embedding.onnx.allminilml6v2.AllMiniLmL6V2EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class OracleConfig {

    @Value("${oracle.groq.api-key}")
    private String groqApiKey;

    @Value("${oracle.groq.base-url}")
    private String groqBaseUrl;

    @Value("${oracle.groq.model}")
    private String groqModel;

    @Value("${oracle.groq.temperature}")
    private double temperature;

    /**
     * Chat model pointed at Groq's OpenAI-compatible endpoint.
     * Free tier supports llama-3.3-70b-versatile with generous rate limits.
     */
    @Bean
    public ChatModel chatLanguageModel() {
        return OpenAiChatModel.builder()
                .baseUrl(groqBaseUrl)
                .apiKey(groqApiKey)
                .modelName(groqModel)
                .temperature(temperature)
                .build();
    }

    /**
     * Local all-MiniLM-L6-v2 embeddings via ONNX — no API cost, runs in-process.
     * 384-dimensional vectors, good quality for general-purpose retrieval.
     */
    @Bean
    public EmbeddingModel embeddingModel() {
        return new AllMiniLmL6V2EmbeddingModel();
    }

    /**
     * RestTemplate for ChromaDB HTTP REST calls.
     */
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
