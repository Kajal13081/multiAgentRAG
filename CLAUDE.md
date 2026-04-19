# ORACLE — Multi-Agent RAG: Developer Guide

> **ORACLE** = Orchestrated Reasoning And Contextual Learning Engine
> Every Claude Code session in this directory auto-loads this file.

---

## Project At A Glance

Domain-agnostic multi-agent RAG system differentiated by:
1. **Contradiction Detection** — retrieved chunks are compared pairwise before synthesis
2. **Self-Critique Loop** — CriticAgent validates the answer is grounded; retries if not
3. **Three-Tier Memory** — Working (session) + Episodic (cross-session) + Semantic (facts)
4. **Provenance Chain** — every answer sentence tagged with its source document
5. **Explainability Trace** — structured JSON showing how the answer was assembled

---

## Tech Stack

| Layer | Technology |
|---|---|
| Language | Java 21 (records, sealed classes, virtual threads) |
| Agent Graph | LangGraph4J (`org.bsc.langgraph4j:langgraph4j-core`) |
| LLM | Groq API — `llama-3.3-70b-versatile` via LangChain4j OpenAI module |
| Embeddings | `all-MiniLM-L6-v2` via LangChain4j ONNX (local, free) |
| Vector DB | ChromaDB (REST client, `http://localhost:8000`) |
| Keyword Search | Apache Lucene BM25 |
| Document Parsing | Apache Tika |
| Working Memory | `ConcurrentHashMap` (in-process, session-scoped) |
| Episodic Memory | ChromaDB `oracle_episodic` collection |
| Semantic Memory | SQLite via JDBC (`oracle-semantic.db`) |
| API | Spring Boot 3 — `POST /api/query`, `POST /api/ingest/*` |

---

## Agent Roster

All agents are Spring `@Component` beans. Each implements `execute(AgentState) → Map<String, Object>`.

| Node Name (in graph) | Class | Role |
|---|---|---|
| `queryAnalyzer` | `QueryAnalyzerNode` | Classify intent (factual/analytical/comparative/temporal), decompose sub-queries |
| `memoryChecker` | `MemoryCheckerNode` | Check Working + Episodic memory; short-circuits graph on cache hit |
| `strategyPlanner` | `StrategyPlannerNode` | Map intent → retrieval strategy (semantic/keyword/hybrid) |
| `retriever` | `SemanticRetrieverNode` | Execute retrieval; routes internally by strategy; merges episodic results |
| `contradictionDetector` | `ContradictionDetectorNode` | Pairwise chunk comparison; surfaces conflicting claims |
| `synthesisAgent` | `SynthesisAgentNode` | Generate `[DOC-docId]`-tagged answer from retrieved context |
| `criticAgent` | `CriticAgentNode` | Verify answer is grounded; triggers retry if not (max 2 retries) |
| `explainabilityAgent` | `ExplainabilityAgentNode` | Parse `[DOC-x]` tags → provenance chain; compute confidence score |
| `memoryConsolidator` | `MemoryConsolidatorNode` | Store Q&A to all three memory tiers; extract facts → semantic memory |

---

## State Schema (`AgentState` keys)

All nodes read from and write to `AgentState` (a LangGraph4J map-based state):

```
query               String   — original user query
sessionId           String   — session identifier
queryIntent         String   — factual | analytical | comparative | temporal
subQueries          List<String>
retrievalStrategy   String   — semantic | keyword | hybrid
workingMemoryHit    boolean  — true if query answered from working memory
episodicResults     List<ChunkResult>
semanticChunks      List<ChunkResult>
fusedChunks         List<ChunkResult>  — final merged list used for synthesis
contradictions      List<Contradiction>
rawAnswer           String   — answer before critique
critiquePassed      boolean
critiqueIssues      List<String>
retryCount          int
finalAnswer         String   — answer after all critique passes
provenanceChain     List<ProvenanceClaim>
reasoningTrace      Map<String,Object>
confidenceScore     double
```

---

## Graph Flow

```
START → queryAnalyzer → memoryChecker
                         ├─[cache hit]→ END
                         └─[miss]→ strategyPlanner → retriever
                                                        → contradictionDetector
                                                        → synthesisAgent → criticAgent
                                                                            ├─[pass]→ explainabilityAgent → memoryConsolidator → END
                                                                            └─[fail, retry<2]→ synthesisAgent
```

---

## Key Coding Conventions

1. **Node pattern**: every agent node is `@Component`, receives `AgentState`, returns `Map<String, Object>` with only the keys it updates.
2. **LLM calls**: all LLM calls use `llm.generate(prompt)` and parse the result defensively — always have a fallback if JSON parsing fails.
3. **Prompts ask for raw JSON** — never markdown-wrapped. Strip ` ```json ` fences before parsing.
4. **No state mutation** — nodes return updates, never modify the incoming state directly.
5. **Scores are [0.0, 1.0]** — ChromaDB returns distance (lower=better); we convert: `score = 1.0 - distance`.

---

## File Map

```
src/main/java/com/multiagentrag/
├── MultiagentragApplication.java   Spring Boot entry point
├── config/
│   └── OracleConfig.java           @Beans: ChatLanguageModel, EmbeddingModel, RestTemplate
├── model/
│   ├── ChunkResult.java            record: retrieved chunk with provenance metadata
│   ├── Contradiction.java          record: two conflicting claims + their sources
│   ├── ProvenanceClaim.java        record: answer sentence + linked source chunks
│   └── OracleResponse.java         record: full API response
├── agents/                         10 LangGraph4J node implementations (see roster above)
├── memory/
│   ├── WorkingMemory.java           ConcurrentHashMap session store
│   ├── EpisodicMemory.java          ChromaDB oracle_episodic collection wrapper
│   └── SemanticMemory.java          SQLite entity/fact store
├── retrieval/
│   ├── VectorStore.java             ChromaDB REST client + embed-on-upsert
│   ├── LuceneRetriever.java         Apache Lucene BM25 index + search
│   └── HybridRetriever.java         RRF fusion (score = Σ 1/(k+rank))
├── ingestion/
│   ├── DocumentParser.java          Apache Tika parser
│   ├── Chunker.java                 Sentence-aware overlapping chunker
│   └── Indexer.java                 Orchestrates parse→chunk→vectorstore+lucene
├── graph/
│   └── OracleGraph.java            LangGraph4J StateGraph @Bean definition
└── api/
    ├── QueryController.java         POST /api/query
    └── IngestController.java        POST /api/ingest/file, /api/ingest/text
```

---

## Running the Application

### Prerequisites
```bash
# 1. Get a free Groq API key at https://console.groq.com
# 2. Start ChromaDB locally
pip install chromadb
chroma run --host localhost --port 8000

# 3. Copy and fill in the env file
cp .env.example .env
# Edit .env: set GROQ_API_KEY=gsk_...
```

### Start the server
```bash
./mvnw spring-boot:run
```

### Quick test
```bash
# Ingest a document
curl -X POST http://localhost:8080/api/ingest/text \
  -H "Content-Type: application/json" \
  -d '{"docId":"test-1","docName":"Test Doc","text":"The Eiffel Tower is in Paris, France."}'

# Query it
curl -X POST http://localhost:8080/api/query \
  -H "Content-Type: application/json" \
  -d '{"query":"Where is the Eiffel Tower?","sessionId":"session-1"}'
```

---

## Dependency Version Notes

If `mvn compile` fails on dependency resolution, check Maven Central for the latest versions:
- LangGraph4J: search `org.bsc.langgraph4j:langgraph4j-core`
- LangChain4j: search `dev.langchain4j:langchain4j`

Update the properties in `pom.xml`:
```xml
<langgraph4j.version>...</langgraph4j.version>
<langchain4j.version>...</langchain4j.version>
```

---

## What NOT to do

- Do not add Docker/docker-compose — not in scope.
- Do not add tests — not in scope for now.
- Do not add authentication or multi-tenancy — not in scope.
- Do not change the package from `com.multiagentrag`.
