package com.multiagentrag.agents;

import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.model.Contradiction;
import com.multiagentrag.model.ProvenanceClaim;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Node 8 — ExplainabilityAgentNode (UNIQUE to ORACLE)
 *
 * Builds the full provenance chain and reasoning trace from the generated answer:
 *   - Parses [DOC-docId] inline tags to link claims to source chunks
 *   - Calculates a confidence score based on provenance coverage and contradictions
 *   - Produces a structured reasoning trace (JSON) summarising the full pipeline run
 */
@Component
public class ExplainabilityAgentNode {

    // Matches tags like [DOC-some-id], [DOC-chunk-3], etc.
    private static final Pattern DOC_TAG_PATTERN = Pattern.compile("\\[DOC-([^\\]]+)\\]");

    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(AgentState state) {
        String rawAnswer        = state.<String>value("rawAnswer").orElse("");
        String queryIntent      = state.<String>value("queryIntent").orElse("unknown");
        String strategy         = state.<String>value("retrievalStrategy").orElse("hybrid");
        List<ChunkResult> chunks = state.<List<ChunkResult>>value("fusedChunks").orElse(List.of());
        List<Contradiction> contradictions = state.<List<Contradiction>>value("contradictions").orElse(List.of());
        boolean critiquePassed  = state.<Boolean>value("critiquePassed").orElse(false);
        int retryCount          = state.<Integer>value("retryCount").orElse(0);

        // Build chunk lookup by docId
        Map<String, ChunkResult> chunkByDocId = new HashMap<>();
        for (ChunkResult c : chunks) {
            chunkByDocId.putIfAbsent(c.docId(), c);
        }

        // Parse provenance: split answer into sentences, link each to cited chunks
        List<ProvenanceClaim> provenanceChain = buildProvenanceChain(rawAnswer, chunkByDocId);

        // Confidence = % of sentences with at least one citation × contradiction penalty
        double citedFraction = provenanceChain.isEmpty() ? 0.0 :
                provenanceChain.stream().filter(p -> !p.sourceChunks().isEmpty()).count()
                / (double) provenanceChain.size();
        double contradictionPenalty = 1.0 - (contradictions.size() * 0.1);
        double confidence = Math.max(0.1, Math.min(1.0, citedFraction * contradictionPenalty));

        Map<String, Object> reasoningTrace = Map.of(
                "queryIntent", queryIntent,
                "retrievalStrategy", strategy,
                "chunksRetrieved", chunks.size(),
                "contradictionsFound", contradictions.size(),
                "critiquePassed", critiquePassed,
                "retryCount", retryCount,
                "provenanceCoverage", provenanceChain.stream()
                        .filter(p -> !p.sourceChunks().isEmpty()).count(),
                "totalSentences", provenanceChain.size(),
                "uniqueSourcesUsed", provenanceChain.stream()
                        .flatMap(p -> p.sourceChunks().stream())
                        .map(ChunkResult::docId)
                        .distinct()
                        .collect(Collectors.toList())
        );

        return Map.of(
                "finalAnswer", rawAnswer,
                "provenanceChain", provenanceChain,
                "confidenceScore", confidence,
                "reasoningTrace", reasoningTrace
        );
    }

    private List<ProvenanceClaim> buildProvenanceChain(String answer,
                                                        Map<String, ChunkResult> chunkByDocId) {
        // Split answer into sentence-level claims
        String[] sentences = answer.split("(?<=[.!?])\\s+");
        List<ProvenanceClaim> chain = new ArrayList<>();

        for (String sentence : sentences) {
            if (sentence.isBlank()) continue;

            List<ChunkResult> cited = new ArrayList<>();
            Matcher m = DOC_TAG_PATTERN.matcher(sentence);
            while (m.find()) {
                String docId = m.group(1);
                ChunkResult chunk = chunkByDocId.get(docId);
                if (chunk != null) cited.add(chunk);
            }

            // Confidence per claim: 1.0 if cited, 0.5 if uncited (may still be correct)
            double claimConfidence = cited.isEmpty() ? 0.5 : 1.0;
            chain.add(new ProvenanceClaim(sentence.trim(), cited, claimConfidence));
        }

        return chain;
    }
}
