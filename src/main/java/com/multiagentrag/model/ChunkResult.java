package com.multiagentrag.model;

import java.io.Serializable;

public record ChunkResult(
        String chunkId,
        String docId,
        String docName,
        String text,
        double score,
        String retrievalMethod   // "semantic" | "keyword" | "hybrid" | "episodic"
) implements Serializable {
    /** Convenience tag shown inline in generated answers, e.g. [DOC-abc123] */
    public String inlineTag() {
        return "[DOC-" + docId + "]";
    }
}
