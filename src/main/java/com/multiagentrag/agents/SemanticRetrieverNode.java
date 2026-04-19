package com.multiagentrag.agents;

import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.retrieval.HybridRetriever;
import com.multiagentrag.retrieval.LuceneRetriever;
import com.multiagentrag.retrieval.VectorStore;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Node 4 — SemanticRetrieverNode
 *
 * Executes retrieval based on the strategy chosen by StrategyPlannerNode:
 *   - "semantic"  → vector similarity search only (ChromaDB)
 *   - "keyword"   → BM25 keyword search only (Lucene)
 *   - "hybrid"    → RRF fusion of both (default)
 *
 * Also incorporates any episodic memory results into the fused chunk list
 * so that past knowledge can influence the current answer.
 */
@Component
public class SemanticRetrieverNode {

    private final VectorStore vectorStore;
    private final LuceneRetriever luceneRetriever;
    private final HybridRetriever hybridRetriever;

    @Value("${oracle.chroma.documents-collection}")
    private String documentsCollection;

    @Value("${oracle.retrieval.top-k:5}")
    private int topK;

    public SemanticRetrieverNode(VectorStore vectorStore,
                                  LuceneRetriever luceneRetriever,
                                  HybridRetriever hybridRetriever) {
        this.vectorStore = vectorStore;
        this.luceneRetriever = luceneRetriever;
        this.hybridRetriever = hybridRetriever;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(AgentState state) {
        String query = state.<String>value("query").orElseThrow();
        String strategy = state.<String>value("retrievalStrategy").orElse("hybrid");
        List<ChunkResult> episodicResults = state.<List<ChunkResult>>value("episodicResults")
                .orElse(List.of());

        List<ChunkResult> retrieved = switch (strategy) {
            case "semantic" -> vectorStore.query(documentsCollection, query, topK);
            case "keyword"  -> luceneRetriever.search(query, topK);
            default         -> hybridRetriever.search(query, topK);
        };

        // Merge episodic results at the end (don't let them crowd out document chunks)
        List<ChunkResult> fused = new ArrayList<>(retrieved);
        for (ChunkResult ep : episodicResults) {
            if (fused.stream().noneMatch(c -> c.chunkId().equals(ep.chunkId()))) {
                fused.add(ep);
            }
        }

        return Map.of(
                "semanticChunks", retrieved,
                "fusedChunks", fused
        );
    }
}
