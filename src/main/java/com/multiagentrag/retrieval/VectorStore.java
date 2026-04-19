package com.multiagentrag.retrieval;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.multiagentrag.model.ChunkResult;
import dev.langchain4j.model.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.*;

/**
 * ChromaDB REST client for vector storage and similarity search.
 * Uses the ChromaDB HTTP API v1 directly — no additional client library needed.
 *
 * Start ChromaDB locally: pip install chromadb && chroma run --host localhost --port 8000
 */
@Component
public class VectorStore {

    private final RestTemplate restTemplate;
    private final EmbeddingModel embeddingModel;
    private final ObjectMapper objectMapper;

    @Value("${oracle.chroma.url}")
    private String chromaUrl;

    // Cache collection UUIDs to avoid repeated lookups
    private final Map<String, String> collectionIdCache = new HashMap<>();

    public VectorStore(RestTemplate restTemplate, EmbeddingModel embeddingModel) {
        this.restTemplate = restTemplate;
        this.embeddingModel = embeddingModel;
        this.objectMapper = new ObjectMapper();
    }

    private static final String TENANT = "default_tenant";
    private static final String DATABASE = "default_database";

    private String collectionsBase() {
        return "/api/v2/tenants/" + TENANT + "/databases/" + DATABASE + "/collections";
    }

    /**
     * Ensures a ChromaDB collection exists (creates if absent) and returns its UUID.
     */
    public String ensureCollection(String name) {
        if (collectionIdCache.containsKey(name)) {
            return collectionIdCache.get(name);
        }

        Map<String, Object> body = Map.of("name", name, "get_or_create", true);
        ResponseEntity<Map> response = post(collectionsBase(), body, Map.class);
        String id = (String) Objects.requireNonNull(response.getBody()).get("id");
        collectionIdCache.put(name, id);
        return id;
    }

    /**
     * Upserts chunks into the given ChromaDB collection.
     * Embeds each chunk's text and stores alongside the original text and metadata.
     */
    public void upsert(String collectionName, List<ChunkResult> chunks) {
        if (chunks.isEmpty()) return;

        String collectionId = ensureCollection(collectionName);

        List<String> ids = new ArrayList<>();
        List<List<Float>> embeddings = new ArrayList<>();
        List<String> documents = new ArrayList<>();
        List<Map<String, Object>> metadatas = new ArrayList<>();

        for (ChunkResult chunk : chunks) {
            ids.add(chunk.chunkId());
            float[] vec = embeddingModel.embed(chunk.text()).content().vector();
            embeddings.add(floatArrayToList(vec));
            documents.add(chunk.text());
            metadatas.add(Map.of(
                    "docId", chunk.docId(),
                    "docName", chunk.docName()
            ));
        }

        Map<String, Object> body = Map.of(
                "ids", ids,
                "embeddings", embeddings,
                "documents", documents,
                "metadatas", metadatas
        );

        post(collectionsBase() + "/" + collectionId + "/upsert", body, Void.class);
    }

    /**
     * Semantic similarity search: embeds the query, returns top-K nearest chunks.
     */
    @SuppressWarnings("unchecked")
    public List<ChunkResult> query(String collectionName, String queryText, int topK) {
        String collectionId;
        try {
            collectionId = ensureCollection(collectionName);
        } catch (Exception e) {
            return List.of();
        }

        float[] queryVec = embeddingModel.embed(queryText).content().vector();

        Map<String, Object> body = Map.of(
                "query_embeddings", List.of(floatArrayToList(queryVec)),
                "n_results", topK,
                "include", List.of("documents", "metadatas", "distances")
        );

        ResponseEntity<Map> response = post(collectionsBase() + "/" + collectionId + "/query", body, Map.class);
        Map<String, Object> result = response.getBody();
        if (result == null) return List.of();

        List<List<String>> allIds = (List<List<String>>) result.get("ids");
        List<List<String>> allDocs = (List<List<String>>) result.get("documents");
        List<List<Map<String, Object>>> allMetas = (List<List<Map<String, Object>>>) result.get("metadatas");
        List<List<Double>> allDistances = (List<List<Double>>) result.get("distances");

        if (allIds == null || allIds.isEmpty()) return List.of();

        List<String> ids = allIds.get(0);
        List<String> docs = allDocs.get(0);
        List<Map<String, Object>> metas = allMetas.get(0);
        List<Double> distances = allDistances.get(0);

        List<ChunkResult> chunks = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            Map<String, Object> meta = metas.get(i);
            double score = 1.0 - distances.get(i); // convert distance to similarity
            chunks.add(new ChunkResult(
                    ids.get(i),
                    (String) meta.getOrDefault("docId", "unknown"),
                    (String) meta.getOrDefault("docName", "unknown"),
                    docs.get(i),
                    score,
                    "semantic"
            ));
        }
        return chunks;
    }

    private <T> ResponseEntity<T> post(String path, Object body, Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Object> entity = new HttpEntity<>(body, headers);
        return restTemplate.exchange(chromaUrl + path, HttpMethod.POST, entity, responseType);
    }

    private List<Float> floatArrayToList(float[] arr) {
        List<Float> list = new ArrayList<>(arr.length);
        for (float f : arr) list.add(f);
        return list;
    }
}
