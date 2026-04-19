package com.multiagentrag.agents;

import com.multiagentrag.model.ChunkResult;
import com.multiagentrag.model.Contradiction;
import dev.langchain4j.model.chat.ChatModel;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Node 6 — SynthesisAgentNode
 *
 * Generates a grounded answer using ONLY the retrieved context.
 * Each claim in the answer is tagged with its source document: [DOC-docId].
 * If contradictions were found, they are noted in the prompt so the LLM
 * can acknowledge them rather than silently picking one side.
 */
@Component
public class SynthesisAgentNode {

    private final ChatModel llm;

    public SynthesisAgentNode(ChatModel llm) {
        this.llm = llm;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> execute(AgentState state) {
        String query = state.<String>value("query").orElseThrow();
        List<ChunkResult> chunks = state.<List<ChunkResult>>value("fusedChunks").orElse(List.of());
        List<Contradiction> contradictions = state.<List<Contradiction>>value("contradictions").orElse(List.of());
        List<String> critiqueIssues = state.<List<String>>value("critiqueIssues").orElse(List.of());
        int retryCount = state.<Integer>value("retryCount").orElse(0);

        if (chunks.isEmpty()) {
            return Map.of("rawAnswer",
                    "I could not find relevant information in the knowledge base to answer this query.");
        }

        String context = buildTaggedContext(chunks);
        String contradictionWarning = buildContradictionNote(contradictions);
        String retryInstruction = buildRetryInstruction(critiqueIssues, retryCount);

        String prompt = """
                You are a precise research assistant. Answer the query using ONLY the provided context.
                Tag every factual claim with its source document ID using the format [DOC-{docId}].
                Example: "The boiling point of water is 100°C [DOC-chemistry-basics]."

                If the context does not contain enough information, say so explicitly.
                Do not make up facts that are not in the context.

                %s%s
                === CONTEXT ===
                %s

                === QUERY ===
                %s

                === ANSWER ===
                """.formatted(contradictionWarning, retryInstruction, context, query);

        String answer = llm.chat(prompt).trim();
        return Map.of("rawAnswer", answer);
    }

    private String buildTaggedContext(List<ChunkResult> chunks) {
        return IntStream.range(0, chunks.size())
                .mapToObj(i -> {
                    ChunkResult c = chunks.get(i);
                    return "[DOC-%s | %s | score=%.2f]\n%s".formatted(
                            c.docId(), c.docName(), c.score(), c.text());
                })
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private String buildContradictionNote(List<Contradiction> contradictions) {
        if (contradictions.isEmpty()) return "";
        StringBuilder sb = new StringBuilder("=== CONTRADICTIONS DETECTED ===\n");
        for (Contradiction c : contradictions) {
            sb.append("• [%s] says: \"%s\"\n".formatted(c.sourceA().docName(), c.claimA()));
            sb.append("  [%s] says: \"%s\"\n".formatted(c.sourceB().docName(), c.claimB()));
            sb.append("  → Acknowledge this conflict in your answer.\n\n");
        }
        return sb + "\n";
    }

    private String buildRetryInstruction(List<String> issues, int retryCount) {
        if (retryCount == 0 || issues.isEmpty()) return "";
        return "=== PREVIOUS ATTEMPT ISSUES (fix these) ===\n" +
               issues.stream().map(i -> "• " + i).collect(Collectors.joining("\n")) +
               "\n\n";
    }
}
