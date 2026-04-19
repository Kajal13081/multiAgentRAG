package com.multiagentrag.model;

import java.io.Serializable;

public record Contradiction(
        String claimA,
        String claimB,
        ChunkResult sourceA,
        ChunkResult sourceB,
        String explanation
) implements Serializable {}
