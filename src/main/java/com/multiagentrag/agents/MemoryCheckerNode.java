package com.multiagentrag.agents;

import com.multiagentrag.memory.EpisodicMemory;
import com.multiagentrag.memory.WorkingMemory;
import com.multiagentrag.model.ChunkResult;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Node 2 — MemoryCheckerNode
 *
 * Checks memory tiers before hitting the vector DB:
 *   1. Working memory (current session) — keyword-overlap heuristic
 *   2. Episodic memory (past sessions) — semantic similarity via ChromaDB
 *
 * If working memory has a cached answer, sets workingMemoryHit=true so the
 * graph can short-circuit to the response without any retrieval.
 */
@Component
public class MemoryCheckerNode {

    private final WorkingMemory workingMemory;
    private final EpisodicMemory episodicMemory;

    public MemoryCheckerNode(WorkingMemory workingMemory, EpisodicMemory episodicMemory) {
        this.workingMemory = workingMemory;
        this.episodicMemory = episodicMemory;
    }

    public Map<String, Object> execute(AgentState state) {
        String query = state.<String>value("query").orElseThrow();
        String sessionId = state.<String>value("sessionId").orElseThrow();

        // 1. Check working memory (fast, no network)
        Optional<String> cached = workingMemory.findRelevantAnswer(sessionId, query);
        if (cached.isPresent()) {
            return Map.of(
                    "workingMemoryHit", true,
                    "finalAnswer", cached.get(),
                    "confidenceScore", 0.85,
                    "reasoningTrace", Map.of(
                            "source", "working_memory",
                            "sessionId", sessionId
                    )
            );
        }

        // 2. Check episodic memory (semantic lookup in ChromaDB)
        List<ChunkResult> episodicResults = episodicMemory.query(query, 3);

        return Map.of(
                "workingMemoryHit", false,
                "episodicResults", episodicResults
        );
    }
}
