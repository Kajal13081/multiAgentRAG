"""ORACLE UML Class Diagram"""
import matplotlib.pyplot as plt
import matplotlib.patches as mpatches
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch
import matplotlib.patheffects as pe

fig, ax = plt.subplots(figsize=(26, 18))
ax.set_xlim(0, 26)
ax.set_ylim(0, 18)
ax.axis('off')
fig.patch.set_facecolor('#FAFAFA')

C_HEADER  = '#2C3E50'
C_BODY    = '#FFFFFF'
C_BORDER  = '#2C3E50'
C_TEXT    = '#1A1A1A'
C_ARROW   = '#34495E'
C_INHERIT = '#E74C3C'
C_COMPOSE = '#2980B9'
C_USE     = '#7F8C8D'

def uml_class(ax, x, y, w, name, fields, methods, header_color=C_HEADER, body_color=C_BODY):
    line_h = 0.32
    fields_h = max(len(fields), 1) * line_h + 0.15
    methods_h = max(len(methods), 1) * line_h + 0.15
    header_h = 0.45
    total_h = header_h + fields_h + methods_h

    # Header
    r = FancyBboxPatch((x, y + fields_h + methods_h), w, header_h,
                       boxstyle="square,pad=0", facecolor=header_color,
                       edgecolor=C_BORDER, linewidth=1.5, zorder=3)
    ax.add_patch(r)
    ax.text(x + w/2, y + fields_h + methods_h + header_h/2, name,
            ha='center', va='center', fontsize=8.5, fontweight='bold',
            color='white', zorder=4, style='italic')

    # Fields section
    r2 = FancyBboxPatch((x, y + methods_h), w, fields_h,
                        boxstyle="square,pad=0", facecolor='#EBF5FB',
                        edgecolor=C_BORDER, linewidth=1.5, zorder=3)
    ax.add_patch(r2)
    for i, f in enumerate(fields):
        ax.text(x + 0.12, y + methods_h + fields_h - 0.12 - i*line_h,
                f, ha='left', va='top', fontsize=6.8, color=C_TEXT, zorder=4,
                fontfamily='monospace')

    # Methods section
    r3 = FancyBboxPatch((x, y), w, methods_h,
                        boxstyle="square,pad=0", facecolor=body_color,
                        edgecolor=C_BORDER, linewidth=1.5, zorder=3)
    ax.add_patch(r3)
    for i, m in enumerate(methods):
        ax.text(x + 0.12, y + methods_h - 0.12 - i*line_h,
                m, ha='left', va='top', fontsize=6.8, color='#1A3A5C', zorder=4,
                fontfamily='monospace')

    return x + w/2, y + total_h, x + w/2, y, x, y + total_h/2, x+w, y + total_h/2

def arrow_line(ax, x1, y1, x2, y2, style='->', color=C_ARROW, lw=1.2, label='', dashed=False):
    ls = '--' if dashed else '-'
    ax.annotate('', xy=(x2, y2), xytext=(x1, y1),
                arrowprops=dict(arrowstyle=style, color=color, lw=lw,
                                linestyle=ls, connectionstyle='arc3,rad=0.05'), zorder=5)
    if label:
        mx, my = (x1+x2)/2, (y1+y2)/2
        ax.text(mx+0.05, my, label, fontsize=6, color=color, style='italic', zorder=6)

ax.text(13, 17.6, 'ORACLE — UML Class Diagram', ha='center', va='center',
        fontsize=15, fontweight='bold', color='#2C3E50')

# ── Classes ───────────────────────────────────────────────────────────────────

# QueryController
uml_class(ax, 0.2, 12.5, 3.8, '«Controller»\nQueryController',
    [' -oracleStateGraph: StateGraph', ' -objectMapper: ObjectMapper'],
    [' +query(req): ResponseEntity', ' +health(): ResponseEntity',
     ' -extractState(obj): AgentState', ' -buildResponse(): OracleResponse'])

# IngestController
uml_class(ax, 0.2, 7.8, 3.8, '«Controller»\nIngestController',
    [' -indexer: Indexer'],
    [' +ingestFile(file,id): ResponseEntity', ' +ingestText(req): ResponseEntity'])

# OracleConfig
uml_class(ax, 0.2, 4.5, 3.8, '«Configuration»\nOracleConfig',
    [' -groqApiKey: String', ' -groqBaseUrl: String', ' -groqModel: String'],
    [' +chatLanguageModel(): ChatModel', ' +embeddingModel(): EmbeddingModel',
     ' +restTemplate(): RestTemplate'])

# OracleGraph
uml_class(ax, 4.4, 14.5, 3.8, '«Configuration»\nOracleGraph',
    [' -queryAnalyzerNode', ' -memoryCheckerNode', ' -strategyPlannerNode',
     ' -semanticRetrieverNode', ' -criticAgentNode'],
    [' +oracleStateGraph(): StateGraph'])

# VectorStore
uml_class(ax, 4.4, 10.5, 3.8, '«Component»\nVectorStore',
    [' -restTemplate: RestTemplate', ' -embeddingModel: EmbeddingModel',
     ' -chromaUrl: String', ' -collectionIdCache: Map'],
    [' +ensureCollection(name): String', ' +upsert(col, chunks): void',
     ' +query(col, text, k): List'])

# LuceneRetriever
uml_class(ax, 4.4, 7.0, 3.8, '«Component»\nLuceneRetriever',
    [' -indexPath: String', ' -analyzer: StandardAnalyzer',
     ' -directory: FSDirectory'],
    [' +index(chunks): void', ' +search(query, k): List'])

# HybridRetriever
uml_class(ax, 4.4, 4.0, 3.8, '«Component»\nHybridRetriever',
    [' -vectorStore: VectorStore', ' -luceneRetriever: LuceneRetriever',
     ' -rrfK: int', ' -topK: int'],
    [' +search(query, k): List', ' +fuse(listA, listB, k): List',
     ' -accumulateRRF(list, scores): void'])

# WorkingMemory
uml_class(ax, 8.8, 14.5, 3.8, '«Component»\nWorkingMemory',
    [' -sessions: ConcurrentHashMap'],
    [' +addTurn(sid,q,a): void', ' +getTurns(sid): List',
     ' +findRelevantAnswer(sid,q): Optional', ' +clearSession(sid): void'])

# EpisodicMemory
uml_class(ax, 8.8, 11.0, 3.8, '«Component»\nEpisodicMemory',
    [' -vectorStore: VectorStore', ' -episodicCollection: String', ' -topK: int'],
    [' +store(sid,query,answer): void', ' +query(text, k): List'])

# SemanticMemory
uml_class(ax, 8.8, 7.5, 3.8, '«Component»\nSemanticMemory',
    [' -connection: Connection', ' -dbPath: String'],
    [' +storeFact(entity,fact,q): void', ' +getFacts(entity): List',
     ' +getAllFactsAsContext(): String'])

# Indexer
uml_class(ax, 8.8, 4.2, 3.8, '«Component»\nIndexer',
    [' -parser: DocumentParser', ' -chunker: Chunker',
     ' -vectorStore: VectorStore', ' -luceneRetriever: LuceneRetriever'],
    [' +ingest(id,name,stream): List', ' +ingestText(id,name,text): List'])

# ChunkResult
uml_class(ax, 13.2, 14.0, 3.8, '«record»\nChunkResult',
    [' +chunkId: String', ' +docId: String', ' +docName: String',
     ' +text: String', ' +score: double', ' +retrievalMethod: String'],
    [' +inlineTag(): String'])

# Contradiction
uml_class(ax, 13.2, 10.0, 3.8, '«record»\nContradiction',
    [' +claimA: String', ' +claimB: String',
     ' +sourceA: ChunkResult', ' +sourceB: ChunkResult', ' +explanation: String'],
    [])

# ProvenanceClaim
uml_class(ax, 13.2, 7.0, 3.8, '«record»\nProvenanceClaim',
    [' +claim: String', ' +sourceChunks: List<ChunkResult>',
     ' +confidence: double'],
    [])

# OracleResponse
uml_class(ax, 13.2, 3.5, 3.8, '«record»\nOracleResponse',
    [' +sessionId: String', ' +answer: String',
     ' +provenanceChain: List<ProvenanceClaim>',
     ' +reasoningTrace: Map', ' +confidence: double',
     ' +contradictions: List<Contradiction>', ' +critiquePassed: boolean'],
    [])

# Agent Nodes (compact)
agent_nodes = [
    ('QueryAnalyzerNode',      17.4, 16.0),
    ('MemoryCheckerNode',      17.4, 14.2),
    ('StrategyPlannerNode',    17.4, 12.8),
    ('SemanticRetrieverNode',  17.4, 11.2),
    ('ContradictionDetectorNode', 17.4, 9.4),
    ('SynthesisAgentNode',     17.4, 7.8),
    ('CriticAgentNode',        17.4, 6.4),
    ('ExplainabilityAgentNode',17.4, 4.8),
    ('MemoryConsolidatorNode', 17.4, 3.2),
]
for name, ax_x, ay in agent_nodes:
    uml_class(ax, ax_x, ay, 4.8, f'«Component»\n{name}',
        [' -llm: ChatModel (where used)', ' -objectMapper: ObjectMapper'],
        [' +execute(state: AgentState): Map'])

# Chunker & DocumentParser
uml_class(ax, 22.4, 14.5, 3.3, '«Component»\nChunker',
    [' -CHUNK_SIZE: 1200', ' -OVERLAP: 200'],
    [' +chunk(text): List<String>'])

uml_class(ax, 22.4, 11.5, 3.3, '«Component»\nDocumentParser',
    [' -tika: Tika'],
    [' +parse(stream, filename): String'])

# ── Relationships ─────────────────────────────────────────────────────────────
# QueryController → OracleGraph
arrow_line(ax, 2.1, 14.5, 6.3, 15.6, color=C_COMPOSE, label='uses')
# QueryController → OracleResponse
arrow_line(ax, 4.0, 13.5, 13.2, 12.5, color=C_USE, dashed=True, label='returns')
# IngestController → Indexer
arrow_line(ax, 2.1, 9.5, 10.7, 6.2, color=C_COMPOSE, label='uses')
# VectorStore ← EpisodicMemory
arrow_line(ax, 10.7, 12.5, 8.2, 12.0, color=C_COMPOSE, label='uses')
# HybridRetriever → VectorStore
arrow_line(ax, 6.3, 5.5, 6.3, 10.5, color=C_COMPOSE)
# HybridRetriever → LuceneRetriever
arrow_line(ax, 7.0, 5.5, 7.0, 7.0, color=C_COMPOSE)
# Indexer → VectorStore
arrow_line(ax, 10.7, 5.5, 8.2, 12.0, color=C_COMPOSE, dashed=True)
# Indexer → LuceneRetriever
arrow_line(ax, 10.7, 5.2, 8.2, 8.5, color=C_COMPOSE, dashed=True)
# Indexer → Chunker
arrow_line(ax, 12.6, 5.5, 22.4, 15.5, color=C_COMPOSE, dashed=True, label='uses')
# OracleResponse → ProvenanceClaim
arrow_line(ax, 15.1, 5.5, 15.1, 9.0, color=C_COMPOSE, label='contains')
# OracleResponse → Contradiction
arrow_line(ax, 16.0, 5.5, 15.8, 10.0, color=C_COMPOSE)
# ProvenanceClaim → ChunkResult
arrow_line(ax, 15.1, 9.0, 15.1, 14.0, color=C_COMPOSE, label='contains')
# Contradiction → ChunkResult
arrow_line(ax, 16.0, 12.0, 16.0, 14.0, color=C_COMPOSE)

# ── Legend ────────────────────────────────────────────────────────────────────
ax.text(0.2, 2.0, 'Relationships:', fontsize=8, fontweight='bold', color='#333333')
arrow_line(ax, 0.2, 1.6, 1.2, 1.6, color=C_COMPOSE)
ax.text(1.3, 1.6, 'Composition/Uses', fontsize=7.5, va='center', color='#333333')
arrow_line(ax, 0.2, 1.1, 1.2, 1.1, color=C_USE, dashed=True)
ax.text(1.3, 1.1, 'Returns/Creates', fontsize=7.5, va='center', color='#333333')

plt.tight_layout(pad=0.2)
plt.savefig('docs/diagrams/class_diagram.png', dpi=150, bbox_inches='tight',
            facecolor=fig.get_facecolor())
print("class_diagram.png saved")
