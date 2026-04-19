package com.multiagentrag.ingestion;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits document text into overlapping chunks suitable for embedding.
 *
 * Strategy: sentence-aware chunking — splits on sentence boundaries,
 * then groups sentences until CHUNK_SIZE tokens is reached, with OVERLAP
 * sentences carried over to the next chunk for context continuity.
 */
@Component
public class Chunker {

    private static final int CHUNK_SIZE_CHARS = 1200;   // ~300 tokens at ~4 chars/token
    private static final int OVERLAP_CHARS    = 200;    // overlap to preserve context at boundaries

    /**
     * Splits text into overlapping chunks. Returns list of chunk strings.
     */
    public List<String> chunk(String text) {
        if (text == null || text.isBlank()) return List.of();

        // Normalize whitespace
        String normalized = text.replaceAll("\\r\\n", "\n")
                                .replaceAll("\\r", "\n")
                                .replaceAll(" {2,}", " ")
                                .trim();

        // Split into sentences (simple heuristic: split on ". ", "! ", "? ", "\n\n")
        String[] sentences = normalized.split("(?<=[.!?])\\s+|(?<=\\n)\\n+");

        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String overlap = "";

        for (String sentence : sentences) {
            if (sentence.isBlank()) continue;

            if (current.length() + sentence.length() > CHUNK_SIZE_CHARS && !current.isEmpty()) {
                chunks.add(current.toString().trim());
                // Start next chunk with overlap from the end of the current one
                String full = current.toString();
                overlap = full.length() > OVERLAP_CHARS
                        ? full.substring(full.length() - OVERLAP_CHARS)
                        : full;
                current = new StringBuilder(overlap).append(" ");
            }

            current.append(sentence).append(" ");
        }

        if (!current.isEmpty()) {
            chunks.add(current.toString().trim());
        }

        return chunks;
    }
}
