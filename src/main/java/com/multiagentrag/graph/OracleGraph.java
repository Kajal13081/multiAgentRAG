package com.multiagentrag.graph;

import com.multiagentrag.agents.*;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.action.AsyncNodeAction;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.bsc.langgraph4j.StateGraph.END;
import static org.bsc.langgraph4j.StateGraph.START;
import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

/**
 * ORACLE LangGraph4J StateGraph definition.
 *
 * Full flow:
 *
 *   START
 *     → queryAnalyzer      (classify intent, decompose sub-queries)
 *     → memoryChecker      (check working + episodic memory)
 *         ├─ [cache hit]   → END  (short-circuit, no retrieval needed)
 *         └─ [miss]        → strategyPlanner
 *     → strategyPlanner    (choose semantic | keyword | hybrid)
 *     → retriever          (SemanticRetrieverNode — routes internally by strategy)
 *     → contradictionDetector
 *     → synthesisAgent     (provenance-tagged answer generation)
 *     → criticAgent        (self-critique)
 *         ├─ [pass]        → explainabilityAgent
 *         └─ [fail, retry] → synthesisAgent  (max 2 retries)
 *     → explainabilityAgent (provenance chain + reasoning trace)
 *     → memoryConsolidator  (store to working + episodic + semantic memory)
 *     → END
 *
 * NOTE: If you encounter API changes between LangGraph4J versions, refer to
 * https://github.com/bsorrentino/langgraph4j for the exact method signatures.
 */
@Configuration
public class OracleGraph {

    private final QueryAnalyzerNode queryAnalyzerNode;
    private final MemoryCheckerNode memoryCheckerNode;
    private final StrategyPlannerNode strategyPlannerNode;
    private final SemanticRetrieverNode semanticRetrieverNode;
    private final ContradictionDetectorNode contradictionDetectorNode;
    private final SynthesisAgentNode synthesisAgentNode;
    private final CriticAgentNode criticAgentNode;
    private final ExplainabilityAgentNode explainabilityAgentNode;
    private final MemoryConsolidatorNode memoryConsolidatorNode;

    public OracleGraph(QueryAnalyzerNode queryAnalyzerNode,
                       MemoryCheckerNode memoryCheckerNode,
                       StrategyPlannerNode strategyPlannerNode,
                       SemanticRetrieverNode semanticRetrieverNode,
                       ContradictionDetectorNode contradictionDetectorNode,
                       SynthesisAgentNode synthesisAgentNode,
                       CriticAgentNode criticAgentNode,
                       ExplainabilityAgentNode explainabilityAgentNode,
                       MemoryConsolidatorNode memoryConsolidatorNode) {
        this.queryAnalyzerNode = queryAnalyzerNode;
        this.memoryCheckerNode = memoryCheckerNode;
        this.strategyPlannerNode = strategyPlannerNode;
        this.semanticRetrieverNode = semanticRetrieverNode;
        this.contradictionDetectorNode = contradictionDetectorNode;
        this.synthesisAgentNode = synthesisAgentNode;
        this.criticAgentNode = criticAgentNode;
        this.explainabilityAgentNode = explainabilityAgentNode;
        this.memoryConsolidatorNode = memoryConsolidatorNode;
    }

    @Bean
    public StateGraph<AgentState> oracleStateGraph() throws Exception {
        return new StateGraph<>(AgentState::new)

                // ── Node registrations ──────────────────────────────────────
                .addNode("queryAnalyzer",        node_async(queryAnalyzerNode::execute))
                .addNode("memoryChecker",        node_async(memoryCheckerNode::execute))
                .addNode("strategyPlanner",      node_async(strategyPlannerNode::execute))
                .addNode("retriever",            node_async(semanticRetrieverNode::execute))
                .addNode("contradictionDetector",node_async(contradictionDetectorNode::execute))
                .addNode("synthesisAgent",       node_async(synthesisAgentNode::execute))
                .addNode("criticAgent",          node_async(criticAgentNode::execute))
                .addNode("explainabilityAgent",  node_async(explainabilityAgentNode::execute))
                .addNode("memoryConsolidator",   node_async(memoryConsolidatorNode::execute))

                // ── Entry edge ───────────────────────────────────────────────
                .addEdge(START, "queryAnalyzer")
                .addEdge("queryAnalyzer", "memoryChecker")

                // ── Memory check: cache-hit short-circuits to END ────────────
                .addConditionalEdges(
                        "memoryChecker",
                        edge_async(state -> state.<Boolean>value("workingMemoryHit").orElse(false)
                                ? "cached" : "miss"),
                        java.util.Map.of(
                                "cached", END,
                                "miss",   "strategyPlanner"
                        )
                )

                // ── Retrieval pipeline ───────────────────────────────────────
                .addEdge("strategyPlanner",       "retriever")
                .addEdge("retriever",             "contradictionDetector")
                .addEdge("contradictionDetector", "synthesisAgent")
                .addEdge("synthesisAgent",        "criticAgent")

                // ── Critic: pass → explainability, fail → retry synthesis ────
                .addConditionalEdges(
                        "criticAgent",
                        edge_async(state -> state.<Boolean>value("critiquePassed").orElse(false)
                                ? "pass" : "retry"),
                        java.util.Map.of(
                                "pass",  "explainabilityAgent",
                                "retry", "synthesisAgent"
                        )
                )

                // ── Finalization ─────────────────────────────────────────────
                .addEdge("explainabilityAgent", "memoryConsolidator")
                .addEdge("memoryConsolidator",  END);
    }
}
