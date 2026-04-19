# PRISM — Multi-Agent RAG System

> **P**rovenance-aware **R**etrieval with **I**ntelligent **S**ynthesis & **M**emory

A domain-agnostic multi-agent Retrieval-Augmented Generation (RAG) system built in Java 21 + Spring Boot. Nine specialized AI agents — orchestrated by a LangGraph4J directed state graph — classify intent, retrieve from hybrid indexes, detect contradictions, self-critique for hallucinations, and consolidate knowledge across sessions. Every answer is traced to its source document with a confidence score.

---

## Key Differentiators

| Feature | What It Does |
|---|---|
| **Contradiction Detection** | Retrieved chunks compared pairwise by LLM before synthesis; conflicts surfaced in the response |
| **Self-Critique Loop** | `CriticAgent` verifies every claim is grounded in context; triggers a retry (max 2) if not |
| **Three-Tier Memory** | Working (in-session) + Episodic (cross-session, vector) + Semantic (entity-fact, SQLite) |
| **Provenance Chain** | Every answer sentence carries a `[DOC-x]` inline tag linked to its source chunk |
| **Explainability Trace** | Structured JSON in every response: intent, strategy, sources used, retry count, confidence |

---

## Tech Stack

| Layer | Technology | Version |
|---|---|---|
| Language | Java (virtual threads, records) | 21 |
| Web Framework | Spring Boot | 3.5.13 |
| Agent Orchestration | LangGraph4J | 1.5.7 |
| LLM Client | LangChain4j + OpenAI module | 1.0.0 |
| LLM Provider | Groq API — `llama-3.3-70b-versatile` | — |
| Embeddings | LangChain4j ONNX `all-MiniLM-L6-v2` (local) | 1.0.0 |
| Vector Database | ChromaDB | 1.0.0 |
| Keyword Search | Apache Lucene (BM25) | 9.10.0 |
| Document Parsing | Apache Tika | 2.9.2 |
| Semantic Memory | SQLite via JDBC | 3.45.3 |
| Build | Maven Wrapper | — |

---

## Architecture

```mermaid
flowchart TD
    Client(["Client"])

    subgraph App["Spring Boot :8080"]
        QC["QueryController\nPOST /api/query"]
        IC["IngestController\nPOST /api/ingest/*"]
        OG["PrismGraph\nLangGraph4J StateGraph"]
        IDX["Indexer\nParser → Chunker → VectorStore + Lucene"]
    end

    subgraph Pipeline["9-Node Agent Pipeline"]
        direction LR
        N1["① QueryAnalyzer"]
        N2["② MemoryChecker"]
        N3["③ StrategyPlanner"]
        N4["④ SemanticRetriever"]
        N5["⑤ ContradictionDetector"]
        N6["⑥ SynthesisAgent"]
        N7["⑦ CriticAgent"]
        N8["⑧ ExplainabilityAgent"]
        N9["⑨ MemoryConsolidator"]
        N1 --> N2 --> N3 --> N4 --> N5 --> N6 --> N7 --> N8 --> N9
    end

    subgraph Stores["Storage"]
        Chroma[("ChromaDB :8000\nprism_documents\nprism_episodic")]
        Lucene[("Lucene Index\n./lucene-index/")]
        SQLite[("SQLite\nprism-semantic.db")]
        WM["WorkingMemory\nConcurrentHashMap"]
    end

    Groq(["Groq API\nllama-3.3-70b"])
    ONNX["ONNX Embeddings\nall-MiniLM-L6-v2"]

    Client -->|"POST /api/query"| QC
    Client -->|"POST /api/ingest/*"| IC
    IC --> IDX
    IDX --> Chroma
    IDX --> Lucene
    IDX -->|embed chunks| ONNX
    QC --> OG --> Pipeline

    N1 & N5 & N6 & N7 & N9 -->|LLM calls| Groq
    N4 -->|vector search| Chroma
    N4 -->|BM25 search| Lucene
    N2 -->|session lookup| WM
    N2 -->|episodic search| Chroma
    N9 --> SQLite & Chroma & WM
```

---

## Agent Pipeline & Graph Flow

```mermaid
flowchart LR
    START(["START"]) --> QA["① QueryAnalyzer\nclassify intent\ndecompose sub-queries"]
    QA --> MC["② MemoryChecker\ncheck working +\nepisodic cache"]
    MC -->|cache hit| END1(["END"])
    MC -->|cache miss| SP["③ StrategyPlanner\nintent → strategy\nsemantic/keyword/hybrid"]
    SP --> SR["④ SemanticRetriever\nexecute retrieval\nRRF fusion"]
    SR --> CD["⑤ ContradictionDetector\npairwise LLM comparison\ntop-4 chunks"]
    CD --> SA["⑥ SynthesisAgent\ngenerate cited answer\nDOC-x tags"]
    SA --> CA["⑦ CriticAgent\nverify grounding\nmax 2 retries"]
    CA -->|critique passed| EA["⑧ ExplainabilityAgent\nparse DOC-x tags\ncompute confidence"]
    CA -->|"fail + retryCount < 2"| SA
    EA --> MEM["⑨ MemoryConsolidator\nwrite to all 3\nmemory tiers"]
    MEM --> END2(["END"])
```

---

## Sequence Diagrams

### Document Ingestion

```mermaid
sequenceDiagram
    participant C as Client
    participant IC as IngestController
    participant CH as Chunker
    participant VS as VectorStore (ChromaDB)
    participant LR as LuceneRetriever

    C->>IC: POST /api/ingest/text {docId, docName, text}
    IC->>CH: chunk(text)
    CH-->>IC: List<String> chunks (1200-char, 200 overlap)
    loop for each chunk
        IC->>VS: upsert(collection, chunkResult)
        VS->>VS: embed(chunk.text) via ONNX → float[384]
        VS->>VS: POST /api/v2/.../upsert → ChromaDB
    end
    IC->>LR: index(chunks) — BM25 write
    LR->>LR: IndexWriter.updateDocument() → FSDirectory
    LR-->>IC: void (indexed)
    IC-->>C: {docId, chunksIndexed, status:"indexed"}
```

### Full Query Pipeline (Cache Miss)

```mermaid
sequenceDiagram
    participant C as Client
    participant G as PrismGraph
    participant QA as QueryAnalyzer
    participant MC as MemChecker
    participant SP as StratPlanner
    participant SR as Retriever
    participant CD as ContraDetect
    participant SA as Synthesis
    participant CA as Critic
    participant EA as Explain
    participant MEM as MemConsol
    participant LLM as Groq LLM

    C->>G: POST /api/query {query, sessionId}
    G->>QA: node 1
    QA->>LLM: classify intent + decompose sub-queries
    LLM-->>QA: {intent:"factual", subQueries:[...]}
    G->>MC: node 2
    MC->>MC: findRelevantAnswer() → cache MISS
    G->>SP: node 3 — intent to strategy
    G->>SR: node 4
    SR->>SR: VectorStore.query() + Lucene.search() + RRF fusion
    G->>CD: node 5 — fusedChunks
    CD->>LLM: pairwise comparison (top-4 = up to 6 pairs)
    LLM-->>CD: {contradicts:false, claimA, claimB}
    G->>SA: node 6
    SA->>LLM: generate cited answer from context
    LLM-->>SA: answer with [DOC-x] inline tags
    G->>CA: node 7
    CA->>LLM: verify every claim is grounded in context
    LLM-->>CA: {passed:true, issues:[]}
    G->>EA: node 8
    EA->>EA: parse [DOC-x] tags → provenanceChain + confidence
    G->>MEM: node 9
    MEM->>MEM: WorkingMemory + EpisodicMemory + SemanticMemory
    G-->>C: PrismResponse {answer, provenance, trace, confidence}
```

### Critic Retry Loop

```mermaid
sequenceDiagram
    participant G as PrismGraph
    participant SA as SynthesisAgent
    participant CA as CriticAgent
    participant LLM as Groq LLM

    G->>SA: execute(state) retryCount=0
    SA->>LLM: generate answer from context + [DOC-x] tags
    LLM-->>SA: rawAnswer (may contain hallucinations)
    G->>CA: execute(state) retryCount=0
    CA->>LLM: verify — is every claim grounded in fusedChunks?
    LLM-->>CA: {passed:false, issues:["claim X unsupported"]}
    Note over G: critiquePassed=false → route back to SynthesisAgent
    G->>SA: execute(state) retryCount=1 + critiqueIssues in prompt
    SA->>LLM: improved prompt — fix listed issues
    LLM-->>SA: grounded answer with citations
    G->>CA: execute(state) retryCount=1
    CA->>LLM: verify grounding again
    LLM-->>CA: {passed:true, issues:[]}
    Note over G: critiquePassed=true → route to ExplainabilityAgent
```

---

## Class Diagram

```mermaid
classDiagram
    class QueryController {
        -StateGraph~AgentState~ prismStateGraph
        +query(QueryRequest) ResponseEntity~PrismResponse~
        +health() ResponseEntity~Map~
    }
    class IngestController {
        -Indexer indexer
        +ingestFile(MultipartFile, String) ResponseEntity
        +ingestText(TextIngestRequest) ResponseEntity
    }
    class PrismConfig {
        +chatLanguageModel() ChatModel
        +embeddingModel() EmbeddingModel
        +restTemplate() RestTemplate
    }
    class VectorStore {
        -RestTemplate restTemplate
        -EmbeddingModel embeddingModel
        -Map collectionIdCache
        +ensureCollection(String) String
        +upsert(String, List) void
        +query(String, String, int) List~ChunkResult~
    }
    class LuceneRetriever {
        -String indexPath
        -StandardAnalyzer analyzer
        +index(List) void
        +search(String, int) List~ChunkResult~
    }
    class HybridRetriever {
        -VectorStore vectorStore
        -LuceneRetriever luceneRetriever
        -int rrfK
        +search(String, int) List~ChunkResult~
        +fuse(List, List, int) List~ChunkResult~
    }
    class WorkingMemory {
        -ConcurrentHashMap sessions
        +addTurn(String, String, String) void
        +findRelevantAnswer(String, String) Optional~String~
    }
    class EpisodicMemory {
        -VectorStore vectorStore
        +store(String, String, String) void
        +query(String, int) List~ChunkResult~
    }
    class SemanticMemory {
        -Connection connection
        +storeFact(String, String, String) void
        +getAllFactsAsContext() String
    }
    class Indexer {
        -DocumentParser parser
        -Chunker chunker
        -VectorStore vectorStore
        -LuceneRetriever luceneRetriever
        +ingest(String, String, InputStream, String) List
        +ingestText(String, String, String) List
    }
    class Chunker {
        -int CHUNK_SIZE_CHARS
        -int OVERLAP_CHARS
        +chunk(String) List~String~
    }
    class DocumentParser {
        -Tika tika
        +parse(InputStream, String) String
    }
    class ChunkResult {
        +String chunkId
        +String docId
        +String docName
        +String text
        +double score
        +String retrievalMethod
        +inlineTag() String
    }
    class Contradiction {
        +String claimA
        +String claimB
        +ChunkResult sourceA
        +ChunkResult sourceB
        +String explanation
    }
    class ProvenanceClaim {
        +String claim
        +List~ChunkResult~ sourceChunks
        +double confidence
    }
    class PrismResponse {
        +String sessionId
        +String answer
        +List~ProvenanceClaim~ provenanceChain
        +Map reasoningTrace
        +double confidence
        +List~Contradiction~ contradictions
        +boolean critiquePassed
    }

    QueryController --> PrismConfig
    QueryController ..> PrismResponse : returns
    IngestController --> Indexer
    Indexer --> VectorStore
    Indexer --> LuceneRetriever
    Indexer --> Chunker
    Indexer --> DocumentParser
    HybridRetriever --> VectorStore
    HybridRetriever --> LuceneRetriever
    EpisodicMemory --> VectorStore
    PrismResponse --> ProvenanceClaim
    PrismResponse --> Contradiction
    ProvenanceClaim --> ChunkResult
    Contradiction --> ChunkResult
```

---

## ER Diagram

```mermaid
erDiagram
    CHROMA_DOCUMENTS {
        string id PK "docId-chunk-n"
        float_array embedding "384-dim all-MiniLM-L6-v2"
        string document "raw chunk text"
        string docId FK
        string docName
    }
    CHROMA_EPISODIC {
        string id PK "ep-UUID"
        float_array embedding "384-dim vector of Q+A text"
        string document "combined Q and A text"
        string sessionId FK
        string docName "episodic-memory"
    }
    SQLITE_FACTS {
        string id PK "UUID"
        string entity "e.g. Eiffel Tower"
        string fact "e.g. Built in 1889"
        string source_query FK "query that produced this"
        string created_at
    }
    LUCENE_INDEX {
        string chunkId PK
        string docId FK
        string docName
        text content "full chunk text for BM25"
    }
    WORKING_MEMORY {
        string sessionId PK
        string query
        string answer
        int turnIndex
    }

    CHROMA_DOCUMENTS ||--|| LUCENE_INDEX : "same chunkId (dual-indexed)"
    WORKING_MEMORY ||--o{ CHROMA_EPISODIC : "session produces episodes"
    CHROMA_EPISODIC }o--o{ SQLITE_FACTS : "episodes yield facts"
```

---

## Project Structure

```
src/main/java/com/multiagentrag/
├── MultiagentragApplication.java       Spring Boot entry point
├── config/
│   └── PrismConfig.java               @Beans: ChatModel, EmbeddingModel, RestTemplate
├── model/
│   ├── ChunkResult.java                record (Serializable) — retrieved chunk + metadata
│   ├── Contradiction.java              record (Serializable) — two conflicting claims
│   ├── ProvenanceClaim.java            record (Serializable) — sentence → source chunks
│   └── PrismResponse.java             record — full API response shape
├── agents/
│   ├── QueryAnalyzerNode.java          Node 1 — intent classification + sub-query decomposition
│   ├── MemoryCheckerNode.java          Node 2 — cache check (working + episodic)
│   ├── StrategyPlannerNode.java        Node 3 — intent → retrieval strategy mapping
│   ├── SemanticRetrieverNode.java      Node 4 — retrieval + episodic merge
│   ├── ContradictionDetectorNode.java  Node 5 — pairwise chunk contradiction detection
│   ├── SynthesisAgentNode.java         Node 6 — cited answer generation
│   ├── CriticAgentNode.java            Node 7 — grounding verification + retry trigger
│   ├── ExplainabilityAgentNode.java    Node 8 — provenance chain + confidence + trace
│   └── MemoryConsolidatorNode.java     Node 9 — write to all three memory tiers
├── graph/
│   └── PrismGraph.java                LangGraph4J StateGraph @Bean
├── retrieval/
│   ├── VectorStore.java                ChromaDB REST client (embed-on-write, v2 API)
│   ├── LuceneRetriever.java            Apache Lucene BM25 index + search
│   └── HybridRetriever.java            RRF fusion of semantic + keyword results
├── memory/
│   ├── WorkingMemory.java              ConcurrentHashMap session store
│   ├── EpisodicMemory.java             ChromaDB prism_episodic collection
│   └── SemanticMemory.java             SQLite entity-fact store
├── ingestion/
│   ├── DocumentParser.java             Apache Tika MIME detection + text extraction
│   ├── Chunker.java                    Sentence-aware overlapping chunker (1200/200 chars)
│   └── Indexer.java                    Orchestrates parse → chunk → vectorstore + lucene
└── api/
    ├── QueryController.java            POST /api/query, GET /api/health
    └── IngestController.java           POST /api/ingest/file, POST /api/ingest/text
```

---

## Getting Started

### Prerequisites

- Java 21+
- Python 3.8+ with `chromadb` installed
- A free [Groq API key](https://console.groq.com)

### 1. Start ChromaDB

```bash
pip install chromadb
chroma run --host localhost --port 8000
```

### 2. Configure environment

```bash
cp .env.example .env
# Set GROQ_API_KEY=gsk_... in .env
```

### 3. Run the application

**Linux / macOS:**
```bash
GROQ_API_KEY=$(grep GROQ_API_KEY .env | cut -d= -f2) ./mvnw spring-boot:run
```

**Windows (PowerShell):**
```powershell
$env:GROQ_API_KEY = "gsk_..."
./mvnw spring-boot:run
```

### 4. Smoke test

```bash
# Health check
curl http://localhost:8080/api/health

# Ingest a document
curl -X POST http://localhost:8080/api/ingest/text \
  -H "Content-Type: application/json" \
  -d '{"docId":"doc-1","docName":"Test Doc","text":"The Eiffel Tower is in Paris, France."}'

# Query it
curl -X POST http://localhost:8080/api/query \
  -H "Content-Type: application/json" \
  -d '{"query":"Where is the Eiffel Tower?","sessionId":"session-1"}'
```

---

## API Reference

### `GET /api/health`
```json
{ "status": "ok", "service": "PRISM RAG" }
```

### `POST /api/ingest/text`

| Field | Type | Required | Description |
|---|---|---|---|
| `docId` | string | No | Stable document ID; UUID generated if absent |
| `docName` | string | No | Human-readable name; defaults to `docId` |
| `text` | string | Yes | Raw text to ingest |

### `POST /api/ingest/file`

Multipart upload. Apache Tika auto-detects PDF, DOCX, TXT, HTML, MD, and 1000+ other formats.

```bash
curl -X POST http://localhost:8080/api/ingest/file \
  -F "file=@report.pdf" \
  -F "docId=report-2024"
```

### `POST /api/query`

| Field | Type | Required | Description |
|---|---|---|---|
| `query` | string | Yes | Natural-language question |
| `sessionId` | string | No | Session identifier for memory; UUID generated if absent |

**Response shape:**

```jsonc
{
  "sessionId": "...",
  "answer": "... [DOC-docId] ...",
  "critiquePassed": true,
  "confidence": 0.95,
  "contradictions": [],         // populated if conflicting sources found
  "provenanceChain": [
    {
      "claim": "sentence from answer",
      "sourceChunks": [{ "chunkId": "...", "docId": "...", "score": 0.92, ... }],
      "confidence": 1.0
    }
  ],
  "reasoningTrace": {
    "queryIntent": "factual",
    "retrievalStrategy": "semantic",
    "chunksRetrieved": 3,
    "contradictionsFound": 0,
    "critiquePassed": true,
    "retryCount": 0,
    "uniqueSourcesUsed": ["doc-1"]
  }
}
```

---

## Key Algorithms

### Reciprocal Rank Fusion (RRF)

Merges semantic (cosine) and keyword (BM25) ranked lists without needing comparable score scales:

```
for each ranked list (semantic, keyword):
    for chunk at rank r (0-indexed):
        rrfScore[chunkId] += 1 / (60 + r + 1)

sort by rrfScore descending → take top-K
```

`k=60` gives a gentle rank drop-off so both retrieval methods contribute fairly.

### Confidence Score

```
citedFraction       = sentences_with_DOC_tag / total_sentences
contradictionPenalty = 1.0 - (contradictionCount × 0.1)
confidence          = clamp(citedFraction × contradictionPenalty, 0.1, 1.0)
```

### Working Memory Recall

```
overlap = words(currentQuery) ∩ words(priorQuery)
if |overlap| / |currentQuery_words| > 0.5  →  cache hit, skip retrieval
```

---

## AgentState Keys

All nine nodes communicate exclusively through `AgentState`. No node mutates incoming state — each returns only the keys it updates.

| Key | Type | Written By |
|---|---|---|
| `query` | `String` | `QueryController` |
| `sessionId` | `String` | `QueryController` |
| `queryIntent` | `String` | `QueryAnalyzerNode` |
| `subQueries` | `List<String>` | `QueryAnalyzerNode` |
| `retrievalStrategy` | `String` | `StrategyPlannerNode` |
| `workingMemoryHit` | `boolean` | `MemoryCheckerNode` |
| `fusedChunks` | `List<ChunkResult>` | `SemanticRetrieverNode` |
| `contradictions` | `List<Contradiction>` | `ContradictionDetectorNode` |
| `rawAnswer` | `String` | `SynthesisAgentNode` |
| `critiquePassed` | `boolean` | `CriticAgentNode` |
| `critiqueIssues` | `List<String>` | `CriticAgentNode` |
| `retryCount` | `int` | `CriticAgentNode` |
| `finalAnswer` | `String` | `ExplainabilityAgentNode` |
| `provenanceChain` | `List<ProvenanceClaim>` | `ExplainabilityAgentNode` |
| `confidenceScore` | `double` | `ExplainabilityAgentNode` |
| `reasoningTrace` | `Map<String,Object>` | `ExplainabilityAgentNode` |

---

## Design Decisions

| Decision | Chosen | Trade-off |
|---|---|---|
| Agent orchestration | LangGraph4J StateGraph | Conditional edges express retry loops cleanly; less mature than Python LangGraph |
| LLM provider | Groq + llama-3.3-70b | Free tier, ~10× lower latency than GPT-4o; less reliable for complex reasoning |
| Embeddings | Local ONNX (all-MiniLM-L6-v2) | Zero cost and latency; 384-dim vectors lower quality than OpenAI 1536-dim |
| Retrieval | Hybrid BM25 + vector via RRF | Catches exact-match terms BM25 misses in pure semantic; doubles retrieval cost |
| Semantic memory store | SQLite | Zero ops single-file; no concurrent multi-process writes |
| Memory tiers | 3-tier (working/episodic/semantic) | Maps to different time horizons; adds operational complexity |

---

## Scalability Notes

- **WorkingMemory** is in-process — multi-instance deployment loses session state → move to Redis
- **6 sequential LLM calls** per query → 5–15 s latency → parallelize contradiction pairs with `CompletableFuture.allOf()`
- **ChromaDB** is single-node local → Chroma Cloud / Weaviate / Pinecone for production
- **Lucene IndexWriter** is single-writer → connection pool or migrate to Elasticsearch
