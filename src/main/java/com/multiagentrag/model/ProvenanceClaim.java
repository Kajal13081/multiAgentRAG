package com.multiagentrag.model;

import java.io.Serializable;
import java.util.List;

public record ProvenanceClaim(
        String claim,
        List<ChunkResult> sourceChunks,
        double confidence
) implements Serializable {}
