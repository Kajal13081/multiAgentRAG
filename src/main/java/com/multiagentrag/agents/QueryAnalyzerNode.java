package com.multiagentrag.agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Node 1 — QueryAnalyzerNode
 *
 * Classifies the user's query intent and decomposes it into focused sub-queries.
 * Intent types:
 *   - factual    → direct fact lookup, best served by semantic retrieval
 *   - analytical → multi-step reasoning, needs hybrid retrieval
 *   - comparative → side-by-side comparison, needs broad retrieval
 *   - temporal   → time-sensitive, keyword retrieval prioritized
 */
@Component
public class QueryAnalyzerNode {

    private final ChatModel llm;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public QueryAnalyzerNode(ChatModel llm) {
        this.llm = llm;
    }

    public Map<String, Object> execute(AgentState state) {
        String query = state.<String>value("query").orElseThrow(() ->
                new IllegalStateException("query is required in OracleState"));

        String prompt = """
                Analyze the following query. Respond ONLY with valid JSON (no markdown, no extra text):
                {
                  "intent": "<factual|analytical|comparative|temporal>",
                  "subQueries": ["<focused sub-query 1>", "<focused sub-query 2>"]
                }

                Rules:
                - intent must be exactly one of: factual, analytical, comparative, temporal
                - subQueries: 1-3 focused sub-queries that decompose the original query.
                  If the query is already focused, return it as a single sub-query.

                Query: %s
                """.formatted(query);

        String raw = llm.chat(prompt).trim();

        try {
            // Strip markdown code fences if present
            String json = raw.replaceAll("```json|```", "").trim();
            JsonNode node = objectMapper.readTree(json);

            String intent = node.path("intent").asText("factual");
            List<String> subQueries = new ArrayList<>();
            node.path("subQueries").forEach(n -> subQueries.add(n.asText()));
            if (subQueries.isEmpty()) subQueries.add(query);

            return Map.of(
                    "queryIntent", intent,
                    "subQueries", subQueries
            );
        } catch (Exception e) {
            // Fallback: treat as factual with original query as sole sub-query
            return Map.of(
                    "queryIntent", "factual",
                    "subQueries", List.of(query)
            );
        }
    }
}
