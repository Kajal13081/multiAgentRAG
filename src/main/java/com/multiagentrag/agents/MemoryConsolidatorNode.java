package com.multiagentrag.agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.multiagentrag.memory.EpisodicMemory;
import com.multiagentrag.memory.SemanticMemory;
import com.multiagentrag.memory.WorkingMemory;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Node 9 — MemoryConsolidatorNode
 *
 * Consolidates a successful Q&A exchange into all three memory tiers:
 *   1. Working memory  — for fast recall within the current session
 *   2. Episodic memory — persists Q&A as embeddings for cross-session recall
 *   3. Semantic memory — extracts key entities/facts into SQLite for long-term enrichment
 *
 * Only stores answers that passed the CriticAgent check.
 */
@Component
public class MemoryConsolidatorNode {

    private final WorkingMemory workingMemory;
    private final EpisodicMemory episodicMemory;
    private final SemanticMemory semanticMemory;
    private final ChatModel llm;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MemoryConsolidatorNode(WorkingMemory workingMemory,
                                   EpisodicMemory episodicMemory,
                                   SemanticMemory semanticMemory,
                                   ChatModel llm) {
        this.workingMemory = workingMemory;
        this.episodicMemory = episodicMemory;
        this.semanticMemory = semanticMemory;
        this.llm = llm;
    }

    public Map<String, Object> execute(AgentState state) {
        String query       = state.<String>value("query").orElseThrow();
        String sessionId   = state.<String>value("sessionId").orElseThrow();
        String finalAnswer = state.<String>value("finalAnswer").orElse("");
        boolean passed     = state.<Boolean>value("critiquePassed").orElse(false);

        if (finalAnswer.isBlank() || !passed) {
            return Map.of(); // Nothing to store for low-quality answers
        }

        // 1. Working memory (always store in active session)
        workingMemory.addTurn(sessionId, query, finalAnswer);

        // 2. Episodic memory (persist for cross-session recall)
        episodicMemory.store(sessionId, query, finalAnswer);

        // 3. Semantic memory — extract and persist key facts
        extractAndStoreFacts(query, finalAnswer);

        return Map.of();
    }

    private void extractAndStoreFacts(String query, String answer) {
        String prompt = """
                Extract the key entity-fact pairs from the following answer.
                Respond ONLY with valid JSON array (no markdown, no extra text):
                [
                  {"entity": "<entity name>", "fact": "<one-sentence fact about the entity>"},
                  ...
                ]

                Limit to the 3 most important facts. Return [] if none are extractable.

                Answer: %s
                """.formatted(truncate(answer, 600));

        try {
            String raw = llm.chat(prompt).trim();
            String json = raw.replaceAll("```json|```", "").trim();
            JsonNode array = objectMapper.readTree(json);

            if (array.isArray()) {
                for (JsonNode node : array) {
                    String entity = node.path("entity").asText("");
                    String fact   = node.path("fact").asText("");
                    if (!entity.isBlank() && !fact.isBlank()) {
                        semanticMemory.storeFact(entity, fact, query);
                    }
                }
            }
        } catch (Exception ignored) {
            // Non-critical — memory consolidation failure should not break the response
        }
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }
}
