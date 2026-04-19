package com.multiagentrag.agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.multiagentrag.model.ChunkResult;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Node 7 — CriticAgentNode (UNIQUE to ORACLE)
 *
 * Verifies the generated answer against retrieved chunks:
 *   - Are all major claims supported by the context?
 *   - Are there hallucinated claims not present in any chunk?
 *
 * If critique fails AND retryCount < maxRetries, sets critiquePassed=false
 * so the graph routes back to SynthesisAgent for a grounded retry.
 * After maxRetries, forces critiquePassed=true to prevent infinite loops.
 */
@Component
public class CriticAgentNode {

    private final ChatModel llm;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${oracle.critic.max-retries:2}")
    private int maxRetries;

    public CriticAgentNode(ChatModel llm) {
        this.llm = llm;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(AgentState state) {
        String rawAnswer = state.<String>value("rawAnswer").orElse("");
        List<ChunkResult> chunks = state.<List<ChunkResult>>value("fusedChunks").orElse(List.of());
        int retryCount = state.<Integer>value("retryCount").orElse(0);

        // Force pass after maxRetries to avoid infinite loop
        if (retryCount >= maxRetries) {
            return Map.of("critiquePassed", true, "retryCount", retryCount);
        }

        String contextSummary = chunks.stream()
                .map(c -> "[DOC-%s]: %s".formatted(c.docId(), truncate(c.text(), 300)))
                .collect(Collectors.joining("\n---\n"));

        String prompt = """
                Evaluate whether the following answer is fully grounded in the provided context.
                Respond ONLY with valid JSON (no markdown):
                {
                  "passed": <true|false>,
                  "issues": ["<issue 1>", "<issue 2>"]
                }

                Rules:
                - passed=true if all major claims in the answer are supported by context
                - passed=false if any claims appear fabricated or unsupported
                - issues: list specific unsupported claims (empty list if passed=true)

                === CONTEXT ===
                %s

                === ANSWER ===
                %s
                """.formatted(contextSummary, rawAnswer);

        try {
            String raw = llm.chat(prompt).trim();
            String json = raw.replaceAll("```json|```", "").trim();
            JsonNode node = objectMapper.readTree(json);

            boolean passed = node.path("passed").asBoolean(true);
            List<String> issues = new ArrayList<>();
            node.path("issues").forEach(n -> issues.add(n.asText()));

            return Map.of(
                    "critiquePassed", passed,
                    "critiqueIssues", issues,
                    "retryCount", retryCount + 1
            );
        } catch (Exception e) {
            // If critique itself fails, assume pass to avoid blocking the pipeline
            return Map.of("critiquePassed", true, "retryCount", retryCount + 1);
        }
    }

    private String truncate(String text, int maxChars) {
        return text.length() <= maxChars ? text : text.substring(0, maxChars) + "...";
    }
}
