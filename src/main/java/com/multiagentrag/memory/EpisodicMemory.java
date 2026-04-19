package com.multiagentrag.memory;

import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.retrieval.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Episodic memory: persists past Q&A pairs as embeddings in a dedicated ChromaDB collection.
 * Allows the system to recall similar past answers without re-retrieving documents.
 * TTL is configurable; by default stored indefinitely.
 */
@Component
public class EpisodicMemory {

    private final VectorStore vectorStore;

    @Value("${oracle.chroma.episodic-collection}")
    private String episodicCollection;

    @Value("${oracle.retrieval.top-k:5}")
    private int topK;

    public EpisodicMemory(VectorStore vectorStore) {
        this.vectorStore = vectorStore;
    }

    /**
     * Stores a Q&A exchange as a searchable episode.
     * The stored text is "Q: {query} A: {answer}" so both parts are embedded together.
     */
    public void store(String sessionId, String query, String answer) {
        String episodeText = "Q: " + query + "\nA: " + answer;
        String episodeId = "ep-" + UUID.randomUUID();

        ChunkResult episode = new ChunkResult(
                episodeId,
                sessionId,
                "episodic-memory",
                episodeText,
                1.0,
                "episodic"
        );

        vectorStore.upsert(episodicCollection, List.of(episode));
    }

    /**
     * Retrieves past Q&A episodes semantically similar to the current query.
     */
    public List<ChunkResult> query(String queryText, int k) {
        return vectorStore.query(episodicCollection, queryText, k);
    }

    public List<ChunkResult> query(String queryText) {
        return query(queryText, topK);
    }
}
