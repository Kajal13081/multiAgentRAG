# ORACLE — Multi-Agent RAG: Technical Knowledge Base

> **ORACLE** = Orchestrated Reasoning And Contextual Learning Engine
> Use this document to revise the full system before a technical interview.

---

## Table of Contents

1. [Project Overview](#1-project-overview)
2. [Tech Stack](#2-tech-stack)
3. [High-Level Architecture (HLD)](#3-high-level-architecture-hld)
4. [Low-Level Design (LLD)](#4-low-level-design-lld)
5. [Database Design](#5-database-design)
6. [API Reference](#6-api-reference)
7. [User Flows & Sequence Diagrams](#7-user-flows--sequence-diagrams)
8. [Data Flow](#8-data-flow)
9. [Key Algorithms & Business Logic](#9-key-algorithms--business-logic)
10. [Concurrency, Caching & Performance](#10-concurrency-caching--performance)
11. [Error Handling & Edge Cases](#11-error-handling--edge-cases)
12. [Security Considerations](#12-security-considerations)
13. [Testing Strategy](#13-testing-strategy)
14. [Trade-offs & Design Decisions](#14-trade-offs--design-decisions)
15. [Interview Talking Points](#15-interview-talking-points)

---

## 1. Project Overview

ORACLE is a domain-agnostic multi-agent Retrieval-Augmented Generation (RAG) system that transforms a document knowledge base into a conversational question-answering engine. Unlike naive RAG pipelines that simply retrieve and generate, ORACLE chains nine specialized AI agents — orchestrated by a directed graph — to classify intent, retrieve from multiple indexes, detect contradictions across sources, generate cited answers, self-critique for hallucinations, and consolidate knowledge across sessions. It is designed for enterprise knowledge workers who need trustworthy, auditable AI answers backed by source documents: every answer sentence is tagged with its origin document, a confidence score is computed, conflicting sources are surfaced explicitly, and a full reasoning trace is returned with every response.

**Key differentiators:** Contradiction detection between retrieved chunks · Self-critique retry loop · Three-tier memory (working/episodic/semantic) · Provenance chain linking every claim to its source · Structured explainability trace.

---

## 2. Tech Stack

| Layer | Technology | Version | Why |
|---|---|---|---|
| Language | Java 21 | 21 | Virtual threads, records, sealed classes — modern concurrency without reactive complexity |
| Web Framework | Spring Boot | 3.5.13 | Auto-configuration, DI, production-ready REST out of the box |
| Agent Orchestration | LangGraph4J | 1.5.7 | Directed state graph with conditional edges; mirrors Python LangGraph API in Java |
| LLM Client | LangChain4j + OpenAI module | 1.0.0 | OpenAI-compatible client works unchanged against Groq's endpoint |
| LLM Provider | Groq API (llama-3.3-70b-versatile) | — | Free tier, ~10× faster than OpenAI GPT-4, OpenAI-compatible REST |
| Embeddings | LangChain4j ONNX (all-MiniLM-L6-v2) | 1.0.0-beta5 | Local, zero-cost, 384-dim, strong general-purpose retrieval quality |
| Vector Database | ChromaDB | 1.0.0 | Simple REST API, local-first, no infra overhead, good Python ecosystem |
| Keyword Search | Apache Lucene (BM25) | 9.10.0 | Gold-standard BM25 implementation; handles exact terms/IDs/proper nouns |
| Document Parsing | Apache Tika | 2.9.2 | Detects and parses 1000+ file formats (PDF, DOCX, HTML, etc.) automatically |
| Semantic Memory | SQLite via JDBC | 3.45.3 | Zero-ops relational store for extracted entity-fact pairs |
| JSON | Jackson | (Spring-managed) | Standard Java JSON library, records serialize cleanly |
| Build | Maven Wrapper | — | Reproducible builds without requiring a local Maven install |

---

## 3. High-Level Architecture (HLD)

### 3.1 System Architecture Diagram

![System Architecture](docs/diagrams/architecture.png)

> Source: [`docs/diagrams/architecture.py`](docs/diagrams/architecture.py)

```mermaid
flowchart TD
    Client(["Client (curl / UI)"])

    subgraph SpringBoot["Spring Boot Application :8080"]
        QC["QueryController\nPOST /api/query"]
        IC["IngestController\nPOST /api/ingest/*"]
        OG["OracleGraph\n(LangGraph4J StateGraph)"]
        IP["Ingestion Pipeline\nParser → Chunker → Indexer"]
    end

    subgraph Agents["Agent Pipeline (9 nodes)"]
        QA["1. QueryAnalyzer"]
        MC["2. MemoryChecker"]
        SP["3. StrategyPlanner"]
        SR["4. SemanticRetriever"]
        CD["5. ContradictionDetector"]
        SA["6. SynthesisAgent"]
        CA["7. CriticAgent"]
        EA["8. ExplainabilityAgent"]
        MCA["9. MemoryConsolidator"]
    end

    subgraph Storage["External Storage"]
        Chroma[("ChromaDB :8000\nVector Store")]
        Lucene[("Lucene Index\n(local filesystem)")]
        SQLite[("SQLite\noracle-semantic.db")]
        WM["Working Memory\n(ConcurrentHashMap)"]
    end

    Groq(["Groq API\nllama-3.3-70b-versatile"])
    Embed["ONNX Embeddings\nall-MiniLM-L6-v2 (local)"]

    Client -->|"POST /api/query"| QC
    Client -->|"POST /api/ingest/*"| IC
    IC --> IP
    IP --> Chroma
    IP --> Lucene
    QC --> OG
    OG --> Agents
    QA & CD & SA & CA & MCA -->|LLM calls| Groq
    SR -->|vector search| Chroma
    SR -->|BM25 search| Lucene
    MC -->|session lookup| WM
    MC -->|episodic search| Chroma
    MCA -->|store facts| SQLite
    MCA -->|store episode| Chroma
    MCA -->|store turn| WM
    SA & CD & QA & CA -->|embed text| Embed
```

### 3.2 Component Breakdown

| Component | Responsibility |
|---|---|
| `QueryController` | REST entry point for queries; compiles the graph, injects initial state, returns `OracleResponse` |
| `IngestController` | REST entry point for document ingestion; delegates to `Indexer` |
| `OracleGraph` | Defines the LangGraph4J `StateGraph` — nodes, edges, and conditional routing |
| Agent nodes (×9) | Each is a Spring `@Component` implementing one reasoning step; reads/writes `AgentState` |
| `VectorStore` | ChromaDB REST client; embeds text on write, returns ranked `ChunkResult` list on query |
| `LuceneRetriever` | Apache Lucene BM25 index; exact-keyword search complement to vector search |
| `HybridRetriever` | Fuses semantic + keyword ranked lists via Reciprocal Rank Fusion (RRF) |
| `WorkingMemory` | In-process `ConcurrentHashMap`; session-scoped turn history with keyword-overlap recall |
| `EpisodicMemory` | ChromaDB collection `oracle_episodic`; semantic recall across sessions |
| `SemanticMemory` | SQLite; stores extracted entity→fact pairs for long-term enrichment |
| `Chunker` | Splits documents into overlapping 1200-char chunks with 200-char overlap |
| `DocumentParser` | Apache Tika wrapper; detects MIME type and extracts plain text from any file |

### 3.3 Request/Response Flow

**Ingest flow:** `Client → IngestController → Indexer → [DocumentParser → Chunker] → VectorStore (ChromaDB) + LuceneRetriever`

**Query flow:** `Client → QueryController → OracleGraph.compile().invoke(state) → 9-node agent pipeline → OracleResponse`

### 3.4 Deployment Topology

```
[Developer Machine]
├── Spring Boot JVM (port 8080)      ← our app
├── ChromaDB Python process (port 8000)  ← vector DB
├── Lucene index (./lucene-index/)   ← filesystem
└── SQLite file (./oracle-semantic.db)  ← filesystem

[External]
└── Groq API (api.groq.com)          ← LLM inference
```

---

## 4. Low-Level Design (LLD)

### 4.1 Package Structure

```
com.multiagentrag/
├── MultiagentragApplication.java   Spring Boot entry point (@SpringBootApplication)
├── config/
│   └── OracleConfig.java           @Beans: ChatModel, EmbeddingModel, RestTemplate
├── model/
│   ├── ChunkResult.java            record (Serializable): retrieved chunk + metadata
│   ├── Contradiction.java          record (Serializable): two conflicting claims
│   ├── ProvenanceClaim.java        record (Serializable): sentence → source chunks
│   └── OracleResponse.java         record: full API response shape
├── agents/
│   ├── QueryAnalyzerNode.java      Node 1: intent classification + sub-query decomposition
│   ├── MemoryCheckerNode.java      Node 2: cache check (working + episodic)
│   ├── StrategyPlannerNode.java    Node 3: intent → retrieval strategy mapping
│   ├── SemanticRetrieverNode.java  Node 4: retrieval execution + episodic merge
│   ├── ContradictionDetectorNode.java  Node 5: pairwise chunk contradiction detection
│   ├── SynthesisAgentNode.java         Node 6: cited answer generation
│   ├── CriticAgentNode.java            Node 7: grounding verification + retry trigger
│   ├── ExplainabilityAgentNode.java    Node 8: provenance chain + confidence + trace
│   └── MemoryConsolidatorNode.java     Node 9: write to all three memory tiers
├── graph/
│   └── OracleGraph.java            @Bean StateGraph with nodes, edges, conditional routing
├── retrieval/
│   ├── VectorStore.java            ChromaDB REST client (embed-on-write, v2 API)
│   ├── LuceneRetriever.java        Apache Lucene BM25 index + search
│   └── HybridRetriever.java        RRF fusion of semantic + keyword results
├── memory/
│   ├── WorkingMemory.java          ConcurrentHashMap session store
│   ├── EpisodicMemory.java         ChromaDB oracle_episodic collection
│   └── SemanticMemory.java         SQLite entity-fact store
├── ingestion/
│   ├── DocumentParser.java         Apache Tika MIME detection + text extraction
│   ├── Chunker.java                Sentence-aware overlapping chunker
│   └── Indexer.java                Orchestrates parse→chunk→vectorstore+lucene
└── api/
    ├── QueryController.java        POST /api/query, GET /api/health
    └── IngestController.java       POST /api/ingest/file, POST /api/ingest/text
```

### 4.2 Class Diagram

![UML Class Diagram](docs/diagrams/class_diagram.png)

> Source: [`docs/diagrams/class_diagram.py`](docs/diagrams/class_diagram.py)

```mermaid
classDiagram
    class QueryController {
        -StateGraph~AgentState~ oracleStateGraph
        +query(QueryRequest) ResponseEntity~OracleResponse~
        +health() ResponseEntity~Map~
        -extractState(Object) AgentState
        -buildResponse(String, AgentState) OracleResponse
    }

    class IngestController {
        -Indexer indexer
        +ingestFile(MultipartFile, String) ResponseEntity~IngestResponse~
        +ingestText(TextIngestRequest) ResponseEntity~IngestResponse~
    }

    class OracleGraph {
        +oracleStateGraph() StateGraph~AgentState~
    }

    class OracleConfig {
        +chatLanguageModel() ChatModel
        +embeddingModel() EmbeddingModel
        +restTemplate() RestTemplate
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

    class OracleResponse {
        +String sessionId
        +String answer
        +List~ProvenanceClaim~ provenanceChain
        +Map reasoningTrace
        +double confidence
        +List~Contradiction~ contradictions
        +boolean critiquePassed
    }

    class VectorStore {
        -RestTemplate restTemplate
        -EmbeddingModel embeddingModel
        -String chromaUrl
        -Map~String,String~ collectionIdCache
        +ensureCollection(String) String
        +upsert(String, List~ChunkResult~) void
        +query(String, String, int) List~ChunkResult~
    }

    class LuceneRetriever {
        -String indexPath
        -StandardAnalyzer analyzer
        -FSDirectory directory
        +index(List~ChunkResult~) void
        +search(String, int) List~ChunkResult~
    }

    class HybridRetriever {
        -VectorStore vectorStore
        -LuceneRetriever luceneRetriever
        -int rrfK
        +search(String, int) List~ChunkResult~
        +fuse(List, List, int) List~ChunkResult~
        -accumulateRRF(List, Map, Map) void
    }

    class WorkingMemory {
        -Map~String,List~ sessions
        +addTurn(String, String, String) void
        +getTurns(String) List
        +findRelevantAnswer(String, String) Optional~String~
        +clearSession(String) void
    }

    class EpisodicMemory {
        -VectorStore vectorStore
        +store(String, String, String) void
        +query(String, int) List~ChunkResult~
    }

    class SemanticMemory {
        -Connection connection
        +storeFact(String, String, String) void
        +getFacts(String) List~Map~
        +getAllFactsAsContext() String
    }

    class Indexer {
        -DocumentParser parser
        -Chunker chunker
        -VectorStore vectorStore
        -LuceneRetriever luceneRetriever
        +ingest(String, String, InputStream, String) List~ChunkResult~
        +ingestText(String, String, String) List~ChunkResult~
    }

    class Chunker {
        -int CHUNK_SIZE_CHARS
        -int OVERLAP_CHARS
        +chunk(String) List~String~
    }

    QueryController --> OracleGraph
    QueryController --> OracleResponse
    IngestController --> Indexer
    Indexer --> VectorStore
    Indexer --> LuceneRetriever
    Indexer --> Chunker
    HybridRetriever --> VectorStore
    HybridRetriever --> LuceneRetriever
    EpisodicMemory --> VectorStore
    OracleResponse --> ProvenanceClaim
    OracleResponse --> Contradiction
    ProvenanceClaim --> ChunkResult
    Contradiction --> ChunkResult
```

### 4.3 Responsibilities & SOLID Principles

| Class | Responsibility | SOLID |
|---|---|---|
| `QueryAnalyzerNode` | Calls LLM to classify intent and decompose query; fallback on parse failure | SRP — only classifies |
| `MemoryCheckerNode` | Checks working memory (fast) then episodic memory (slow) before retrieval | SRP — only checks cache |
| `StrategyPlannerNode` | Pure function: intent string → strategy string, no I/O | SRP, OCP — extend by adding cases |
| `SemanticRetrieverNode` | Dispatches to the right retriever based on strategy; merges episodic results | SRP — only retrieves |
| `ContradictionDetectorNode` | Pairwise LLM comparison of top-4 chunks; limits cost to 6 LLM calls | SRP — only detects conflicts |
| `SynthesisAgentNode` | Generates `[DOC-x]`-tagged answer; includes contradiction warnings and retry instructions | SRP — only generates |
| `CriticAgentNode` | Verifies grounding; forces pass after `maxRetries` to prevent infinite loops | SRP — only critiques |
| `ExplainabilityAgentNode` | Parses `[DOC-x]` tags, builds provenance chain, computes confidence score | SRP — only explains |
| `MemoryConsolidatorNode` | Writes to all three memory tiers; LLM extracts entity-fact pairs | SRP — only consolidates |
| `VectorStore` | ChromaDB REST client; encapsulates embedding and HTTP details | SRP, DIP — injected EmbeddingModel |
| `HybridRetriever` | RRF fusion algorithm; orchestrates two retrievers | SRP — only fuses |
| `WorkingMemory` | Thread-safe in-process session store with keyword overlap heuristic | SRP — only session memory |

### 4.4 Design Patterns

| Pattern | Where Used | Why |
|---|---|---|
| **Chain of Responsibility** | LangGraph4J agent pipeline | Each node handles one step and passes state forward |
| **Strategy** | `StrategyPlannerNode` → `SemanticRetrieverNode` | Retrieval strategy (semantic/keyword/hybrid) selected at runtime |
| **Template Method** | `AgentState` read/write pattern in every node | All nodes follow the same: read state → compute → return updates |
| **Factory** | `AgentState::new` passed to `StateGraph` | Graph constructs fresh state objects via constructor reference |
| **Cache-Aside** | `VectorStore.collectionIdCache` | Collection UUIDs cached in-memory to avoid repeated ChromaDB lookups |
| **Decorator** | `node_async()` / `edge_async()` wrappers | Synchronous node logic wrapped into async interface LangGraph4J requires |
| **Builder** | `OpenAiChatModel.builder()` in `OracleConfig` | Fluent construction of the LLM client with all parameters |

---

## 5. Database Design

### 5.1 Storage Overview

ORACLE uses three distinct storage systems, each optimized for a different access pattern:

| Store | Technology | Data | Access Pattern |
|---|---|---|---|
| Document vectors | ChromaDB (`oracle_documents`) | Chunk embeddings + metadata | Write-once, read-many similarity search |
| Episodic memory | ChromaDB (`oracle_episodic`) | Q&A pair embeddings | Write-on-answer, read-on-query |
| Semantic facts | SQLite (`oracle-semantic.db`) | Entity → fact rows | Append-only write, entity-filter read |
| Keyword index | Lucene (`./lucene-index/`) | Inverted BM25 index | Write-on-ingest, read-on-query |
| Working memory | JVM heap (`ConcurrentHashMap`) | Session turn list | Write-on-turn, read-on-query |

### 5.2 ER Diagram

![ER Diagram](docs/diagrams/er_diagram.png)

> Source: [`docs/diagrams/er_diagram.py`](docs/diagrams/er_diagram.py)

```mermaid
erDiagram
    CHROMADB_DOCUMENTS {
        string id PK
        float[] embedding
        string text
        string docId
        string docName
    }

    CHROMADB_EPISODIC {
        string id PK
        float[] embedding
        string text
        string sessionId
        string docName
    }

    SQLITE_FACTS {
        string id PK
        string entity
        string fact
        string source_query
        string created_at
    }

    LUCENE_INDEX {
        string chunkId PK
        string docId
        string docName
        text content
    }

    CHROMADB_DOCUMENTS ||--o{ LUCENE_INDEX : "same chunkId"
    CHROMADB_EPISODIC }o--|| SQLITE_FACTS : "session produces facts"
```

### 5.3 SQLite Schema

```sql
CREATE TABLE IF NOT EXISTS facts (
    id           TEXT PRIMARY KEY,       -- UUID
    entity       TEXT NOT NULL,          -- e.g. "Eiffel Tower"
    fact         TEXT NOT NULL,          -- e.g. "Built in 1889 by Gustave Eiffel"
    source_query TEXT,                   -- the query that produced this fact
    created_at   TEXT DEFAULT (datetime('now'))
);

CREATE INDEX IF NOT EXISTS idx_facts_entity ON facts(entity);
-- Entity index enables fast LIKE queries for fact enrichment
```

### 5.4 ChromaDB Collection Schemas

**`oracle_documents`** — ingested document chunks:

| Field | Type | Description |
|---|---|---|
| `id` | string | `{docId}-chunk-{n}` |
| `embedding` | float[384] | all-MiniLM-L6-v2 vector |
| `document` | string | raw chunk text |
| `metadata.docId` | string | parent document ID |
| `metadata.docName` | string | human-readable filename |

**`oracle_episodic`** — past Q&A pairs:

| Field | Type | Description |
|---|---|---|
| `id` | string | `ep-{UUID}` |
| `embedding` | float[384] | embedding of "Q: ... A: ..." text |
| `document` | string | combined Q&A text |
| `metadata.docId` | string | sessionId (reuses docId field) |
| `metadata.docName` | string | `"episodic-memory"` |

---

## 6. API Reference

### 6.1 GET /api/health

| Field | Value |
|---|---|
| Method | GET |
| Path | `/api/health` |
| Auth | None |
| Purpose | Liveness check |

**Response `200`:**
```json
{ "status": "ok", "service": "ORACLE RAG" }
```

---

### 6.2 POST /api/ingest/text

| Field | Value |
|---|---|
| Method | POST |
| Path | `/api/ingest/text` |
| Content-Type | `application/json` |
| Auth | None |
| Purpose | Ingest raw text into the knowledge base |

**Request body:**
```json
{
  "docId":   "wiki-paris",          // optional — UUID generated if absent
  "docName": "Paris Wikipedia",     // optional — defaults to docId
  "text":    "Paris is the capital of France..."
}
```

**Response `200`:**
```json
{
  "docId":         "wiki-paris",
  "docName":       "Paris Wikipedia",
  "chunksIndexed": 3,
  "status":        "indexed"
}
```

**Error codes:** `500` — ChromaDB unreachable, Lucene write failure

---

### 6.3 POST /api/ingest/file

| Field | Value |
|---|---|
| Method | POST |
| Path | `/api/ingest/file` |
| Content-Type | `multipart/form-data` |
| Auth | None |
| Purpose | Upload and ingest a file (PDF, DOCX, TXT, HTML, MD, etc.) |

**Request params:**

| Param | Type | Required | Description |
|---|---|---|---|
| `file` | MultipartFile | Yes | The document to ingest |
| `docId` | string | No | Stable ID; UUID if absent |

**Response `200`:** Same shape as `/api/ingest/text`

---

### 6.4 POST /api/query

| Field | Value |
|---|---|
| Method | POST |
| Path | `/api/query` |
| Content-Type | `application/json` |
| Auth | None |
| Purpose | Run the full ORACLE agent pipeline against the knowledge base |

**Request body:**
```json
{
  "query":     "Where is the Eiffel Tower?",
  "sessionId": "user-session-abc"   // optional — UUID generated if absent
}
```

**Response `200`:**
```json
{
  "sessionId": "user-session-abc",
  "answer": "The Eiffel Tower is in Paris, France [DOC-test-1].",
  "critiquePassed": true,
  "confidence": 1.0,
  "contradictions": [],
  "provenanceChain": [
    {
      "claim": "The Eiffel Tower is in Paris, France [DOC-test-1].",
      "sourceChunks": [
        {
          "chunkId": "test-1-chunk-0",
          "docId":   "test-1",
          "docName": "Eiffel Tower Doc",
          "text":    "The Eiffel Tower is in Paris...",
          "score":   0.57,
          "retrievalMethod": "semantic"
        }
      ],
      "confidence": 1.0
    }
  ],
  "reasoningTrace": {
    "queryIntent":        "factual",
    "retrievalStrategy":  "semantic",
    "chunksRetrieved":    1,
    "contradictionsFound":0,
    "critiquePassed":     true,
    "retryCount":         0,
    "provenanceCoverage": 1,
    "totalSentences":     1,
    "uniqueSourcesUsed":  ["test-1"]
  }
}
```

**Error codes:** `500` — graph execution failure, LLM timeout, ChromaDB unreachable

---

## 7. User Flows & Sequence Diagrams

> Source: [`docs/diagrams/sequence_diagrams.py`](docs/diagrams/sequence_diagrams.py)

### 7.1 Document Ingestion Flow

![Ingestion Sequence](docs/diagrams/sequence_ingest.png)

```mermaid
sequenceDiagram
    participant C as Client
    participant IC as IngestController
    participant P as DocumentParser
    participant CH as Chunker
    participant VS as VectorStore (ChromaDB)
    participant LR as LuceneRetriever

    C->>IC: POST /api/ingest/text {docId, text}
    IC->>CH: chunk(text)
    CH-->>IC: List<String> chunks
    loop for each chunk
        IC->>VS: upsert(collection, chunkResult)
        VS->>VS: embed(text) via ONNX
        VS->>VS: POST /api/v2/.../upsert → ChromaDB
        IC->>LR: index(chunkResult)
        LR->>LR: write to Lucene FSDirectory
    end
    IC-->>C: {docId, chunksIndexed, status}
```

### 7.2 Query — Cache Hit (Working Memory)

```mermaid
sequenceDiagram
    participant C as Client
    participant QC as QueryController
    participant G as OracleGraph
    participant QA as QueryAnalyzer
    participant MC as MemoryChecker
    participant WM as WorkingMemory

    C->>QC: POST /api/query {query, sessionId}
    QC->>G: compile().invoke(state)
    G->>QA: execute(state)
    QA-->>G: {queryIntent, subQueries}
    G->>MC: execute(state)
    MC->>WM: findRelevantAnswer(sessionId, query)
    WM-->>MC: Optional<String> (hit!)
    MC-->>G: {workingMemoryHit: true, finalAnswer}
    G-->>QC: AgentState (short-circuit, skip retrieval)
    QC-->>C: OracleResponse (fast, no LLM calls for retrieval)
```

### 7.3 Query — Full Pipeline (Cache Miss)

![Full Query Pipeline Sequence](docs/diagrams/sequence_query.png)

```mermaid
sequenceDiagram
    participant C as Client
    participant G as OracleGraph
    participant QA as QueryAnalyzer
    participant MC as MemoryChecker
    participant SP as StrategyPlanner
    participant SR as SemanticRetriever
    participant CD as ContradictionDetector
    participant SA as SynthesisAgent
    participant CA as CriticAgent
    participant EA as ExplainabilityAgent
    participant MCA as MemoryConsolidator
    participant Groq as Groq LLM

    C->>G: invoke(initialState)
    G->>QA: execute → Groq: classify intent
    Groq-->>QA: {intent, subQueries}
    G->>MC: check memory → cache miss
    G->>SP: intent → strategy (e.g. "semantic")
    G->>SR: retrieve from ChromaDB + Lucene
    G->>CD: compare top-4 chunks pairwise via Groq
    Groq-->>CD: contradiction JSON
    G->>SA: generate cited answer via Groq
    Groq-->>SA: answer with [DOC-x] tags
    G->>CA: verify grounding via Groq
    alt critique passes
        Groq-->>CA: {passed: true}
        G->>EA: build provenance chain + confidence
        G->>MCA: store to WorkingMemory + ChromaDB + SQLite
    else critique fails and retryCount < 2
        Groq-->>CA: {passed: false, issues: [...]}
        G->>SA: retry with issue instructions
    end
    G-->>C: OracleResponse
```

### 7.4 Critic Retry Loop

![Critic Retry Sequence](docs/diagrams/sequence_critic_retry.png)

```mermaid
sequenceDiagram
    participant G as OracleGraph
    participant SA as SynthesisAgent
    participant CA as CriticAgent
    participant Groq as Groq LLM

    G->>SA: generate answer (retryCount=0)
    SA->>Groq: prompt with context
    Groq-->>SA: answer (possibly hallucinated)
    G->>CA: critique answer
    CA->>Groq: verify grounding
    Groq-->>CA: {passed: false, issues: ["claim X not in context"]}
    note over G: retryCount=1 < maxRetries=2 → route back
    G->>SA: retry with issues listed in prompt
    SA->>Groq: improved prompt with fix instructions
    Groq-->>SA: grounded answer
    G->>CA: critique again
    CA->>Groq: verify
    Groq-->>CA: {passed: true}
    note over G: route forward to ExplainabilityAgent
```

### 7.5 Hybrid Retrieval Flow

```mermaid
sequenceDiagram
    participant SR as SemanticRetriever
    participant VS as VectorStore
    participant LR as LuceneRetriever
    participant HR as HybridRetriever
    participant EM as EpisodicMemory

    SR->>HR: search(query, topK)
    HR->>VS: query(collection, query, topK×2)
    VS->>VS: embed(query) via ONNX
    VS-->>HR: List<ChunkResult> semantic (ranked by cosine sim)
    HR->>LR: search(query, topK×2)
    LR-->>HR: List<ChunkResult> keyword (ranked by BM25 score)
    HR->>HR: RRF fusion: score = Σ 1/(60 + rank)
    HR-->>SR: top-K fused ChunkResults (tagged "hybrid")
    SR->>EM: get episodic results from state
    SR->>SR: merge episodic (dedup by chunkId)
    SR-->>G: {semanticChunks, fusedChunks}
```

---

## 8. Data Flow

![Data Flow Diagram](docs/diagrams/dataflow.png)

> Source: [`docs/diagrams/dataflow.py`](docs/diagrams/dataflow.py)

```
[INPUT] Raw text / file
    │
    ▼
DocumentParser (Apache Tika)
    │  plain text string
    ▼
Chunker
    │  List<String> — 1200-char overlapping chunks, 200-char overlap
    ▼
Indexer
    ├──► VectorStore.upsert()
    │       │  embed each chunk via ONNX (384-dim float[])
    │       └──► ChromaDB /api/v2/.../upsert
    │
    └──► LuceneRetriever.index()
            └──► Lucene FSDirectory (BM25 inverted index)

[QUERY] User question
    │
    ▼
QueryAnalyzerNode  →  Groq LLM  →  {intent, subQueries}
    │
    ▼
MemoryCheckerNode
    ├── WorkingMemory (keyword overlap heuristic)  →  [HIT] → END
    └── EpisodicMemory (vector search ChromaDB)   →  [MISS] continue
    │
    ▼
StrategyPlannerNode  →  {retrievalStrategy}
    │
    ▼
SemanticRetrieverNode
    ├── semantic:  VectorStore.query()  →  cosine similarity top-K
    ├── keyword:   LuceneRetriever.search()  →  BM25 top-K
    └── hybrid:    HybridRetriever.search()  →  RRF(semantic, keyword)
    │
    ▼  List<ChunkResult> fusedChunks
ContradictionDetectorNode  →  Groq LLM (pairwise)  →  List<Contradiction>
    │
    ▼
SynthesisAgentNode  →  Groq LLM  →  answer with [DOC-x] tags
    │
    ▼
CriticAgentNode  →  Groq LLM  →  {passed, issues}
    │  [fail + retry < 2] ──► back to SynthesisAgent
    │  [pass]
    ▼
ExplainabilityAgentNode
    │  regex parse [DOC-x] tags → ProvenanceClaim[]
    │  compute confidence = citedFraction × (1 - 0.1×contradictions)
    ▼
MemoryConsolidatorNode
    ├── WorkingMemory.addTurn(sessionId, query, answer)
    ├── EpisodicMemory.store()  →  ChromaDB oracle_episodic
    └── SemanticMemory.storeFact()  →  SQLite facts table

[OUTPUT] OracleResponse {answer, provenanceChain, reasoningTrace, confidence, contradictions}
```

---

## 9. Key Algorithms & Business Logic

### 9.1 Reciprocal Rank Fusion (RRF)

Merges two ranked lists (semantic + keyword) into a single ranking without needing comparable scores.

```
For each result list L:
    For each chunk at rank r (0-indexed):
        rrfScore[chunk.chunkId] += 1 / (k + r + 1)    where k = 60

Sort chunks by rrfScore descending → take top-K
```

**Why k=60?** Empirically reduces the dominance of rank-1 results. With k=60, rank-0 contributes 1/61 ≈ 0.016 and rank-10 contributes 1/71 ≈ 0.014 — a gentler drop-off than smaller k values.

### 9.2 Confidence Score Calculation

```
citedFraction = count(sentences with ≥1 [DOC-x] tag) / totalSentences
contradictionPenalty = 1.0 - (contradictionCount × 0.1)
confidence = clamp(citedFraction × contradictionPenalty, 0.1, 1.0)
```

Each sentence without a `[DOC-x]` tag reduces confidence. Each contradiction found deducts 10%.

### 9.3 Working Memory Recall Heuristic

```
queryWords = set(query.toLowerCase().split("\\W+"))
for each prior turn in session:
    priorWords = set(priorQuery.split("\\W+"))
    overlap = priorWords ∩ queryWords
    if |overlap| / |queryWords| > 0.5:
        return priorAnswer   ← cache hit
```

Simple but fast: no embedding needed for within-session recall.

### 9.4 Sentence-Aware Chunker

```
CHUNK_SIZE = 1200 chars (~300 tokens)
OVERLAP    = 200 chars

sentences = split text on ". " | "! " | "? " | "\n\n"
current = ""
for sentence in sentences:
    if len(current) + len(sentence) > CHUNK_SIZE:
        chunks.add(current.trim())
        overlap = current[-200:]          ← preserve context at boundary
        current = overlap + " " + sentence
    else:
        current += sentence + " "
chunks.add(current.trim())
```

Overlap ensures a concept spanning a chunk boundary isn't lost.

### 9.5 Critic Retry Logic

```
if retryCount >= maxRetries (default 2):
    force critiquePassed = true    ← prevent infinite loop
    return

call LLM to verify answer grounding
if passed:
    critiquePassed = true
else:
    critiquePassed = false
    critiqueIssues = [list of ungrounded claims]
    retryCount += 1
    → graph routes back to SynthesisAgent
```

Retry prompt includes `critiqueIssues` so the LLM knows exactly what to fix.

### 9.6 Contradiction Detection (Pairwise)

```
topChunks = fusedChunks.sortByScore().take(4)  ← max 4 → 6 pairs

for (i, j) in pairs(topChunks):
    prompt LLM: "Do chunk A and chunk B make contradictory claims? JSON: {contradicts, claimA, claimB, explanation}"
    if contradicts == true:
        contradictions.add(Contradiction(claimA, claimB, sourceA, sourceB, explanation))
```

Limited to top-4 chunks = max 6 LLM calls to control cost.

---

## 10. Concurrency, Caching & Performance

### Threading Model

- Spring Boot runs on virtual threads (Java 21) — each HTTP request gets its own lightweight thread
- LangGraph4J executes the agent graph synchronously within that thread; all `AsyncNodeAction` futures resolve inline
- `WorkingMemory` uses `ConcurrentHashMap` — safe for concurrent session access without locks

### Caching Strategy

| Cache | What | Where | TTL |
|---|---|---|---|
| Collection ID cache | ChromaDB collection UUID → string | `VectorStore.collectionIdCache` (HashMap) | JVM lifetime |
| Working memory | Session Q&A history | `WorkingMemory.sessions` (ConcurrentHashMap) | Session lifetime |
| ONNX model | Embedding model weights loaded once | JVM heap via LangChain4j | JVM lifetime |

### Performance Characteristics

| Operation | Approx. latency | Bottleneck |
|---|---|---|
| Embedding (ONNX, local) | ~50ms per chunk | CPU/RAM |
| ChromaDB upsert | ~100ms per batch | Local network |
| Lucene index write | ~10ms per batch | Disk |
| Groq LLM call | ~500–2000ms | Network + Groq rate limit |
| Full query pipeline | ~5–15s | 4–6 sequential Groq calls |
| Working memory hit | <5ms | In-process |

**Bottleneck:** The query pipeline makes up to 6 sequential LLM calls (QueryAnalyzer + ContradictionDetector×n_pairs + SynthesisAgent + CriticAgent). Each call is ~500–2000ms → total latency ~5–15s.

### Optimizations Applied

- Contradiction detection limited to top-4 chunks (max 6 pairs) to cap LLM calls
- Collection UUID cached in-memory to avoid one ChromaDB lookup per request
- Episodic search runs only on cache miss (MemoryCheckerNode short-circuits)
- Chunking uses char count (not token count) — fast, no tokenizer call needed

---

## 11. Error Handling & Edge Cases

### Strategy

- **LLM calls**: all wrapped in try/catch; fallback to safe defaults (e.g., `critiquePassed=true`, `queryIntent="factual"`)
- **ChromaDB**: connection errors surface as `500` with message; empty collection returns `[]` gracefully
- **Lucene**: `IOException` and `ParseException` caught; empty results returned silently (index may be empty on first run)
- **Empty context**: `SynthesisAgentNode` returns `"I could not find relevant information..."` when `fusedChunks` is empty

### Common Failure Modes

| Failure | How Handled |
|---|---|
| ChromaDB down | `500` with `"Connection refused"` in response message |
| Groq API error / timeout | Exception propagates; node catches and uses fallback |
| JSON parse failure from LLM | try/catch → fallback defaults (e.g., `intent="factual"`) |
| LLM returns markdown-wrapped JSON | Strip triple-backtick fences (` ```json `, ` ``` `) via `replaceAll()` before Jackson parsing |
| Empty document / blank text | `Chunker.chunk()` returns `List.of()` → `Indexer` stores nothing |
| Critique fails twice | `CriticAgentNode` forces `critiquePassed=true` on `retryCount >= maxRetries` |
| Working memory not found | `MemoryCheckerNode` returns `workingMemoryHit=false`; pipeline continues |
| `NotSerializableException` in state | Model records implement `Serializable` (fixed during build) |

---

## 12. Security Considerations

### Secrets Management

- Groq API key stored in `.env` file, never committed to source control (`.env` in `.gitignore`)
- Spring reads key via `${GROQ_API_KEY}` environment variable injection
- `.env.example` provided with placeholder for onboarding

### Input Validation

- `docId` and `sessionId`: sanitized with blank-check; UUID generated if absent
- Lucene queries: `QueryParser.escape(queryText)` called before parsing to prevent Lucene injection
- ChromaDB inputs: passed through Jackson serialization (no raw string interpolation)
- No SQL injection risk: all SQLite queries use `PreparedStatement` with `?` parameters

### Known Gaps (in-scope for discussion)

- No authentication or authorization on any endpoint (not in scope per requirements)
- No rate limiting — Groq API rate limits apply externally
- ChromaDB runs without auth in local dev mode
- API key visible in `.env` on local filesystem

---

## 13. Testing Strategy

> Tests are not in scope per project requirements, but here is the intended strategy:

### Unit Tests (per node)

Each agent node is a plain Java class — trivially testable:
```java
QueryAnalyzerNode node = new QueryAnalyzerNode(mockChatModel);
Map<String, Object> result = node.execute(stateWith("query", "What is X?"));
assertEquals("factual", result.get("queryIntent"));
```

### Integration Tests

- `VectorStore`: test against a real ChromaDB instance (or Testcontainers)
- `LuceneRetriever`: test index+search round-trip with a temp directory
- `SemanticMemory`: test with an in-memory SQLite (`:memory:` JDBC URL)

### End-to-End Tests

- Ingest a known document → query for a fact in it → assert `[DOC-x]` tag in answer
- Ingest two contradictory documents → query the contested fact → assert `contradictions.size() > 0`
- Same query twice in a session → assert second response uses working memory (`workingMemoryHit=true`)

### What Would Make This Production-Ready

- MockMvc tests for all REST endpoints
- Parameterized tests for all intent→strategy mappings
- Contract tests for ChromaDB API version compatibility

---

## 14. Trade-offs & Design Decisions

### Decision 1: LangGraph4J for Agent Orchestration

**Considered:** Plain Spring service chain · LangGraph4J  
**Chosen:** LangGraph4J  
**Why:** Conditional edges, retry loops, and state management are graph problems. A plain service chain cannot express "route back to node X if condition Y". LangGraph4J gives this with minimal boilerplate.  
**Trade-off:** LangGraph4J is less mature than Python LangGraph; some API differences emerged (e.g., `SCHEMA` removed, `node_async` required).

### Decision 2: Groq + llama-3.3-70b over OpenAI GPT-4

**Considered:** OpenAI GPT-4o · Groq llama-3.3-70b  
**Chosen:** Groq  
**Why:** Free tier, ~10× lower latency, OpenAI-compatible API (zero code change to switch).  
**Trade-off:** Less reliable for complex reasoning; rate limits apply on free tier.

### Decision 3: Local ONNX Embeddings over API Embeddings

**Considered:** OpenAI `text-embedding-3-small` · Local `all-MiniLM-L6-v2` (ONNX)  
**Chosen:** Local ONNX  
**Why:** Zero cost, zero network latency, no API dependency for a critical path operation. 384-dim vectors are small and fast.  
**Trade-off:** Lower quality than OpenAI's 1536-dim embeddings for nuanced semantic similarity.

### Decision 4: ChromaDB + Lucene (Hybrid) over ChromaDB alone

**Considered:** Vector-only retrieval · Hybrid BM25 + vector  
**Chosen:** Hybrid  
**Why:** Pure semantic search misses exact-match terms (product names, IDs, version numbers, acronyms). BM25 catches these precisely. Hybrid via RRF consistently outperforms either alone.  
**Trade-off:** Double the retrieval cost; two indexes to maintain.

### Decision 5: SQLite for Semantic Memory

**Considered:** PostgreSQL · SQLite  
**Chosen:** SQLite  
**Why:** Zero ops (single file), sufficient for entity-fact storage volume, JDBC support built into JVM.  
**Trade-off:** No concurrent writes from multiple processes; single-writer bottleneck.

### Decision 6: Three-Tier Memory Architecture

**Considered:** No memory (stateless RAG) · Single memory tier · Three-tier  
**Chosen:** Three-tier (working/episodic/semantic)  
**Why:** Each tier serves a different time horizon. Working memory provides sub-second in-session recall. Episodic provides cross-session context. Semantic builds a long-term fact base that can enrich future retrievals.  
**Trade-off:** Complexity; three stores to maintain; current implementation doesn't inject semantic facts back into retrieval prompts yet.

### Decision 7: Pairwise Contradiction Detection

**Considered:** No contradiction detection · Full pairwise · Top-4 pairwise  
**Chosen:** Top-4 pairwise (max 6 LLM calls)  
**Why:** Full pairwise on 10 chunks = 45 LLM calls — too expensive. Top-4 by score covers the most relevant chunks at reasonable cost.  
**Trade-off:** Contradictions in lower-ranked chunks are missed.

---

## 15. Interview Talking Points

### Most Impressive Technical Decisions

- **Graph-based agent orchestration**: using LangGraph4J gives explicit, debuggable control flow — conditional edges allow the critic retry loop and memory short-circuit without any if/else spaghetti in service code
- **RRF fusion**: a well-known IR technique that doesn't require score normalization — you can combine BM25 and cosine similarity scores (which have incompatible ranges) without any scaling
- **Pairwise contradiction detection**: most RAG systems silently concatenate conflicting chunks; ORACLE explicitly surfaces conflicts and passes them to synthesis so the LLM can acknowledge disagreement rather than arbitrarily choose one source
- **Three-tier memory with different time horizons**: maps directly to human memory psychology (working → episodic → semantic); each tier is optimized for its access pattern
- **Provenance chain via inline tags**: `[DOC-x]` tags parsed by regex are simpler and more reliable than asking the LLM to output structured JSON provenance — the LLM is good at tagging inline, not at producing consistent JSON structure

### Scalability Considerations

- **Horizontal scaling blocker**: `WorkingMemory` is in-process — multi-instance deployment would lose session state. Fix: move to Redis
- **LLM latency**: 6 sequential Groq calls per query → 5–15s. Fix: parallelize contradiction detection pairs; cache LLM responses for repeated queries
- **ChromaDB single-node**: no clustering in current setup. Fix: Chroma Cloud or Weaviate/Pinecone for production
- **Lucene single-writer**: `IndexWriter` is not shared across requests. Fix: connection pool or switch to Elasticsearch

### What I Would Do Differently

1. **Parallel LLM calls**: contradiction pairs are independent — run them concurrently via `CompletableFuture.allOf()`
2. **Streaming responses**: return the answer as it generates (Server-Sent Events) instead of waiting for the full pipeline
3. **Inject semantic facts into retrieval**: `SemanticMemory.getAllFactsAsContext()` exists but isn't wired into the synthesis prompt yet
4. **Structured output from LLM**: use Groq's JSON mode to guarantee valid JSON without manual fence-stripping
5. **Observability**: add OpenTelemetry traces per agent node to measure exactly where latency is spent
6. **Redis for working memory**: replace `ConcurrentHashMap` with Redis for multi-instance session sharing
7. **Embedding cache**: cache `(text → float[])` to avoid re-embedding the same text on repeated ingestion

### One-Liner Definitions for Interview

| Term | One-liner |
|---|---|
| RAG | Retrieval-Augmented Generation — ground LLM answers in retrieved documents instead of model weights |
| Embedding | Dense vector representation of text; semantically similar texts have nearby vectors |
| BM25 | Probabilistic keyword scoring formula; better than TF-IDF for short queries |
| RRF | Reciprocal Rank Fusion — merges ranked lists by summing `1/(k+rank)` per item |
| LangGraph4J | Java port of LangGraph; defines agent pipelines as directed state graphs |
| Provenance | Tracing which source document supports each claim in the answer |
| ChromaDB | Open-source vector database with a simple REST/Python API |
| Agent | A stateless function that reads shared state, calls tools/LLMs, and returns state updates |
| Virtual threads | Java 21 feature — lightweight threads managed by the JVM, not the OS; enables high concurrency without reactive programming |
