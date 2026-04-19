package com.multiagentrag.retrieval;

import com.multiagentrag.model.ChunkResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Hybrid retriever: fuses semantic (vector) and keyword (BM25) results
 * using Reciprocal Rank Fusion (RRF).
 *
 * RRF score = Σ 1 / (k + rank_i)
 * where k=60 is a smoothing constant that reduces the impact of high-ranked outliers.
 */
@Component
public class HybridRetriever {

    private final VectorStore vectorStore;
    private final LuceneRetriever luceneRetriever;

    @Value("${oracle.retrieval.rrf-k:60}")
    private int rrfK;

    @Value("${oracle.retrieval.top-k:5}")
    private int topK;

    @Value("${oracle.chroma.documents-collection}")
    private String documentsCollection;

    public HybridRetriever(VectorStore vectorStore, LuceneRetriever luceneRetriever) {
        this.vectorStore = vectorStore;
        this.luceneRetriever = luceneRetriever;
    }

    /**
     * Runs semantic and keyword search, fuses their ranked lists via RRF,
     * and returns the top-K de-duplicated results.
     */
    public List<ChunkResult> search(String query, int k) {
        List<ChunkResult> semanticResults = vectorStore.query(documentsCollection, query, k * 2);
        List<ChunkResult> keywordResults = luceneRetriever.search(query, k * 2);
        return fuse(semanticResults, keywordResults, k);
    }

    public List<ChunkResult> search(String query) {
        return search(query, topK);
    }

    /**
     * RRF fusion: merges two ranked lists and re-scores by reciprocal rank sum.
     */
    List<ChunkResult> fuse(List<ChunkResult> listA, List<ChunkResult> listB, int k) {
        Map<String, Double> rrfScores = new LinkedHashMap<>();
        Map<String, ChunkResult> chunkById = new LinkedHashMap<>();

        accumulateRRF(listA, rrfScores, chunkById);
        accumulateRRF(listB, rrfScores, chunkById);

        return rrfScores.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(k)
                .map(e -> {
                    ChunkResult original = chunkById.get(e.getKey());
                    // Return a new ChunkResult tagged as "hybrid" with the RRF score
                    return new ChunkResult(
                            original.chunkId(),
                            original.docId(),
                            original.docName(),
                            original.text(),
                            e.getValue(),
                            "hybrid"
                    );
                })
                .toList();
    }

    private void accumulateRRF(List<ChunkResult> list,
                                Map<String, Double> scores,
                                Map<String, ChunkResult> chunkById) {
        for (int rank = 0; rank < list.size(); rank++) {
            ChunkResult chunk = list.get(rank);
            double rrfScore = 1.0 / (rrfK + rank + 1);
            scores.merge(chunk.chunkId(), rrfScore, Double::sum);
            chunkById.putIfAbsent(chunk.chunkId(), chunk);
        }
    }
}
