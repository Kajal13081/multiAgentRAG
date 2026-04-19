package com.multiagentrag.retrieval;

import com.multiagentrag.model.ChunkResult;
import jakarta.annotation.PostConstruct;
import org.apache.lucene.analysis.standard.StandardAnalyzer;
import org.apache.lucene.document.*;
import org.apache.lucene.index.*;
import org.apache.lucene.queryparser.classic.ParseException;
import org.apache.lucene.queryparser.classic.QueryParser;
import org.apache.lucene.search.*;
import org.apache.lucene.search.similarities.BM25Similarity;
import org.apache.lucene.store.FSDirectory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * BM25 keyword retriever backed by Apache Lucene.
 * Complements semantic search: handles exact-match terms, proper nouns, IDs.
 */
@Component
public class LuceneRetriever {

    @Value("${oracle.lucene.index-path}")
    private String indexPath;

    private StandardAnalyzer analyzer;
    private FSDirectory directory;

    @PostConstruct
    public void init() throws IOException {
        this.analyzer = new StandardAnalyzer();
        this.directory = FSDirectory.open(Paths.get(indexPath));
    }

    /**
     * Indexes a batch of chunks for BM25 retrieval.
     * Each chunk is stored with its chunkId, docId, docName, and text content.
     */
    public void index(List<ChunkResult> chunks) throws IOException {
        IndexWriterConfig config = new IndexWriterConfig(analyzer);
        config.setSimilarity(new BM25Similarity());
        config.setOpenMode(IndexWriterConfig.OpenMode.CREATE_OR_APPEND);

        try (IndexWriter writer = new IndexWriter(directory, config)) {
            for (ChunkResult chunk : chunks) {
                Document doc = new Document();
                doc.add(new StringField("chunkId", chunk.chunkId(), Field.Store.YES));
                doc.add(new StringField("docId", chunk.docId(), Field.Store.YES));
                doc.add(new StoredField("docName", chunk.docName()));
                doc.add(new TextField("content", chunk.text(), Field.Store.YES));
                writer.updateDocument(new Term("chunkId", chunk.chunkId()), doc);
            }
            writer.commit();
        }
    }

    /**
     * BM25 search returning the top-K matching chunks.
     * Sanitizes the query string to avoid Lucene special character errors.
     */
    public List<ChunkResult> search(String queryText, int topK) {
        List<ChunkResult> results = new ArrayList<>();

        try (DirectoryReader reader = DirectoryReader.open(directory)) {
            IndexSearcher searcher = new IndexSearcher(reader);
            searcher.setSimilarity(new BM25Similarity());

            String sanitized = QueryParser.escape(queryText);
            QueryParser parser = new QueryParser("content", analyzer);
            Query query = parser.parse(sanitized);

            TopDocs topDocs = searcher.search(query, topK);
            for (ScoreDoc scoreDoc : topDocs.scoreDocs) {
                Document doc = searcher.doc(scoreDoc.doc);
                results.add(new ChunkResult(
                        doc.get("chunkId"),
                        doc.get("docId"),
                        doc.get("docName"),
                        doc.get("content"),
                        scoreDoc.score,
                        "keyword"
                ));
            }
        } catch (IOException | ParseException e) {
            // Index may be empty on first run — return empty list
        }

        return results;
    }
}
