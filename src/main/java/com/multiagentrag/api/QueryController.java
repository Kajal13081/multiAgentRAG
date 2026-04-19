package com.multiagentrag.api;

import com.multiagentrag.model.*;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * POST /api/query — invoke the full ORACLE agent graph and return a structured response.
 *
 * Request body:
 * {
 *   "query":     "What is the capital of France?",
 *   "sessionId": "user-session-abc123"   (optional, auto-generated if absent)
 * }
 *
 * Response: OracleResponse with answer, provenanceChain, reasoningTrace, confidence, contradictions.
 */
@RestController
@RequestMapping("/api")
public class QueryController {

    private final StateGraph<AgentState> oracleStateGraph;

    public QueryController(StateGraph<AgentState> oracleStateGraph) {
        this.oracleStateGraph = oracleStateGraph;
    }

    @PostMapping("/query")
    public ResponseEntity<OracleResponse> query(@RequestBody QueryRequest request) throws Exception {
        String sessionId = (request.sessionId() != null && !request.sessionId().isBlank())
                ? request.sessionId()
                : UUID.randomUUID().toString();

        Map<String, Object> initialState = new HashMap<>();
        initialState.put("query", request.query());
        initialState.put("sessionId", sessionId);
        initialState.put("retryCount", 0);
        initialState.put("workingMemoryHit", false);
        initialState.put("critiquePassed", false);
        initialState.put("contradictions", List.of());
        initialState.put("episodicResults", List.of());
        initialState.put("fusedChunks", List.of());
        initialState.put("critiqueIssues", List.of());

        // Compile and invoke the graph
        var compiledGraph = oracleStateGraph.compile();
        var result = compiledGraph.invoke(initialState);

        // Extract final state (API may return Optional or Map.Entry depending on version)
        AgentState finalState = extractState(result);

        OracleResponse response = buildResponse(sessionId, finalState);
        return ResponseEntity.ok(response);
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "ok", "service", "ORACLE RAG"));
    }

    // ── State extraction (version-safe helper) ─────────────────────────────

    @SuppressWarnings("unchecked")
    private AgentState extractState(Object result) {
        if (result instanceof Optional<?> opt) {
            return opt.map(v -> {
                if (v instanceof Map.Entry<?, ?> entry) return (AgentState) entry.getValue();
                if (v instanceof AgentState s) return s;
                return null;
            }).orElseThrow(() -> new RuntimeException("Graph returned empty result"));
        }
        if (result instanceof Map.Entry<?, ?> entry) return (AgentState) entry.getValue();
        if (result instanceof AgentState s) return s;
        throw new IllegalStateException("Unexpected graph result type: " + result.getClass());
    }

    // ── Response builder ───────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private OracleResponse buildResponse(String sessionId, AgentState state) {
        String answer = state.<String>value("finalAnswer")
                .or(() -> state.<String>value("rawAnswer"))
                .orElse("No answer generated.");

        List<ProvenanceClaim> provenance = state.<List<ProvenanceClaim>>value("provenanceChain")
                .orElse(List.of());

        Map<String, Object> trace = state.<Map<String, Object>>value("reasoningTrace")
                .orElse(Map.of());

        double confidence = state.<Double>value("confidenceScore").orElse(0.5);

        List<Contradiction> contradictions = state.<List<Contradiction>>value("contradictions")
                .orElse(List.of());

        boolean critiquePassed = state.<Boolean>value("critiquePassed").orElse(false);

        return new OracleResponse(sessionId, answer, provenance, trace,
                confidence, contradictions, critiquePassed);
    }

    // ── Request record ─────────────────────────────────────────────────────

    public record QueryRequest(String query, String sessionId) {}
}
