package com.multiagentrag.agents;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.model.Contradiction;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Node 5 — ContradictionDetectorNode (UNIQUE to ORACLE)
 *
 * Compares retrieved chunks pairwise and surfaces factual contradictions.
 * Most RAG systems ignore conflicting information and silently concatenate chunks.
 * ORACLE surfaces conflicts explicitly so the user knows when sources disagree.
 *
 * To limit LLM calls, only the top pairs by score are compared (max 6 pairs).
 */
@Component
public class ContradictionDetectorNode {

    private final ChatModel llm;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public ContradictionDetectorNode(ChatModel llm) {
        this.llm = llm;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(AgentState state) {
        List<ChunkResult> chunks = state.<List<ChunkResult>>value("fusedChunks").orElse(List.of());

        if (chunks.size() < 2) {
            return Map.of("contradictions", List.of());
        }

        List<Contradiction> contradictions = new ArrayList<>();
        // Compare top chunks pairwise (limit to 4 chunks = 6 pairs to control LLM cost)
        List<ChunkResult> topChunks = chunks.stream()
                .sorted((a, b) -> Double.compare(b.score(), a.score()))
                .limit(4)
                .toList();

        for (int i = 0; i < topChunks.size(); i++) {
            for (int j = i + 1; j < topChunks.size(); j++) {
                ChunkResult a = topChunks.get(i);
                ChunkResult b = topChunks.get(j);

                Contradiction c = checkPair(a, b);
                if (c != null) contradictions.add(c);
            }
        }

        return Map.of("contradictions", contradictions);
    }

    private Contradiction checkPair(ChunkResult a, ChunkResult b) {
        String prompt = """
                Do these two text excerpts make contradictory factual claims?
                Respond ONLY with valid JSON (no markdown):
                {
                  "contradicts": <true|false>,
                  "claimA": "<the specific claim from Text A, or empty string>",
                  "claimB": "<the specific claim from Text B that contradicts it, or empty string>",
                  "explanation": "<brief explanation, or empty string>"
                }

                Text A [%s]:
                %s

                Text B [%s]:
                %s
                """.formatted(a.docName(), truncate(a.text(), 400),
                              b.docName(), truncate(b.text(), 400));

        try {
            String raw = llm.chat(prompt).trim();
            String json = raw.replaceAll("```json|```", "").trim();
            JsonNode node = objectMapper.readTree(json);

            if (node.path("contradicts").asBoolean(false)) {
                return new Contradiction(
                        node.path("claimA").asText(""),
                        node.path("claimB").asText(""),
                        a, b,
                        node.path("explanation").asText("")
                );
            }
        } catch (Exception ignored) {
            // Non-critical — skip this pair if LLM response is malformed
        }

        return null;
    }

    private String truncate(String text, int maxChars) {
        return text.length() <= maxChars ? text : text.substring(0, maxChars) + "...";
    }
}
