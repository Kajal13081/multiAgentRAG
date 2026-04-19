package com.multiagentrag.model;

import java.util.List;
import java.util.Map;

/**
 * The structured response returned by POST /api/query.
 * Includes the final answer, provenance chain, reasoning trace, and any contradictions found.
 */
public record OracleResponse(
        String sessionId,
        String answer,
        List<ProvenanceClaim> provenanceChain,
        Map<String, Object> reasoningTrace,
        double confidence,
        List<Contradiction> contradictions,
        boolean critiquePassed
) {}
