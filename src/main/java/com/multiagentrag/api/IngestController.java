package com.multiagentrag.api;

import com.multiagentrag.ingestion.Indexer;
import com.multiagentrag.model.ChunkResult;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Ingestion endpoints — add documents to the ORACLE knowledge base.
 *
 * POST /api/ingest/file   — upload a file (PDF, DOCX, HTML, TXT, MD, …)
 * POST /api/ingest/text   — ingest raw text directly
 */
@RestController
@RequestMapping("/api/ingest")
public class IngestController {

    private final Indexer indexer;

    public IngestController(Indexer indexer) {
        this.indexer = indexer;
    }

    /**
     * Upload a file. Apache Tika auto-detects the format.
     *
     * Example (curl):
     *   curl -X POST http://localhost:8080/api/ingest/file \
     *        -F "file=@report.pdf" \
     *        -F "docId=report-2025"
     */
    @PostMapping("/file")
    public ResponseEntity<IngestResponse> ingestFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "docId", required = false) String docId) throws Exception {

        String resolvedDocId = (docId != null && !docId.isBlank()) ? docId : UUID.randomUUID().toString();
        String docName = file.getOriginalFilename() != null ? file.getOriginalFilename() : resolvedDocId;

        List<ChunkResult> chunks = indexer.ingest(
                resolvedDocId, docName,
                file.getInputStream(), docName);

        return ResponseEntity.ok(new IngestResponse(resolvedDocId, docName, chunks.size(), "indexed"));
    }

    /**
     * Ingest raw text directly.
     *
     * Example (curl):
     *   curl -X POST http://localhost:8080/api/ingest/text \
     *        -H "Content-Type: application/json" \
     *        -d '{"docId":"wiki-java","docName":"Java Wiki","text":"Java is a programming language..."}'
     */
    @PostMapping("/text")
    public ResponseEntity<IngestResponse> ingestText(@RequestBody TextIngestRequest request) throws Exception {
        String docId   = (request.docId()   != null && !request.docId().isBlank())
                ? request.docId()   : UUID.randomUUID().toString();
        String docName = (request.docName() != null && !request.docName().isBlank())
                ? request.docName() : docId;

        List<ChunkResult> chunks = indexer.ingestText(docId, docName, request.text());

        return ResponseEntity.ok(new IngestResponse(docId, docName, chunks.size(), "indexed"));
    }

    // ── Request / Response records ─────────────────────────────────────────

    public record TextIngestRequest(String docId, String docName, String text) {}

    public record IngestResponse(String docId, String docName, int chunksIndexed, String status) {}
}
