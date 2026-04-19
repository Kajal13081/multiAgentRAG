package com.multiagentrag.agents;

import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Node 3 — StrategyPlannerNode
 *
 * Maps query intent to a retrieval strategy, ensuring the right retrievers are used:
 *   - factual    → semantic  (vector similarity is sufficient for direct fact lookup)
 *   - analytical → hybrid    (needs both precise keywords and semantic context)
 *   - comparative→ hybrid    (needs broad coverage from both retrieval methods)
 *   - temporal   → keyword   (recent events, version numbers, dates — keyword wins)
 */
@Component
public class StrategyPlannerNode {

    public Map<String, Object> execute(AgentState state) {
        String intent = state.<String>value("queryIntent").orElse("factual");

        String strategy = switch (intent) {
            case "factual"     -> "semantic";
            case "analytical"  -> "hybrid";
            case "comparative" -> "hybrid";
            case "temporal"    -> "keyword";
            default            -> "hybrid";
        };

        return Map.of("retrievalStrategy", strategy);
    }
}
