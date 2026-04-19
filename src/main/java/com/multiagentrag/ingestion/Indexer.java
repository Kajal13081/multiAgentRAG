package com.multiagentrag.ingestion;

import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.retrieval.LuceneRetriever;
import com.multiagentrag.retrieval.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates the full ingestion pipeline:
 *   DocumentParser → Chunker → VectorStore (ChromaDB) + LuceneRetriever (BM25)
 *
 * Both vector and keyword indexes are populated so hybrid retrieval works correctly.
 */
@Component
public class Indexer {

    private final DocumentParser parser;
    private final Chunker chunker;
    private final VectorStore vectorStore;
    private final LuceneRetriever luceneRetriever;

    @Value("${oracle.chroma.documents-collection}")
    private String documentsCollection;

    public Indexer(DocumentParser parser, Chunker chunker,
                   VectorStore vectorStore, LuceneRetriever luceneRetriever) {
        this.parser = parser;
        this.chunker = chunker;
        this.vectorStore = vectorStore;
        this.luceneRetriever = luceneRetriever;
    }

    /**
     * Full ingestion: parse → chunk → embed+store in ChromaDB → index in Lucene.
     *
     * @param docId   stable document identifier (caller-provided)
     * @param docName human-readable file name shown in provenance tags
     * @param content raw document bytes as InputStream
     * @param filename original filename for MIME-type detection
     * @return list of ChunkResult objects that were indexed
     */
    public List<ChunkResult> ingest(String docId, String docName,
                                    InputStream content, String filename) throws Exception {
        String text = parser.parse(content, filename);
        List<String> chunkTexts = chunker.chunk(text);

        List<ChunkResult> chunks = new ArrayList<>();
        for (int i = 0; i < chunkTexts.size(); i++) {
            String chunkId = docId + "-chunk-" + i;
            chunks.add(new ChunkResult(chunkId, docId, docName, chunkTexts.get(i), 1.0, "ingested"));
        }

        // Store in both indexes
        vectorStore.upsert(documentsCollection, chunks);
        luceneRetriever.index(chunks);

        return chunks;
    }

    /**
     * Convenience overload for raw text (no parsing needed).
     */
    public List<ChunkResult> ingestText(String docId, String docName, String text) throws Exception {
        List<String> chunkTexts = chunker.chunk(text);

        List<ChunkResult> chunks = new ArrayList<>();
        for (int i = 0; i < chunkTexts.size(); i++) {
            String chunkId = docId + "-chunk-" + i;
            chunks.add(new ChunkResult(chunkId, docId, docName, chunkTexts.get(i), 1.0, "ingested"));
        }

        vectorStore.upsert(documentsCollection, chunks);
        luceneRetriever.index(chunks);

        return chunks;
    }
}
