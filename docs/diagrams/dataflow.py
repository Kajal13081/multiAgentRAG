"""ORACLE Data Flow Diagram"""
import matplotlib.pyplot as plt
import matplotlib.patches as mpatches
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch

fig, ax = plt.subplots(figsize=(22, 15))
ax.set_xlim(0, 22)
ax.set_ylim(0, 15)
ax.axis('off')
fig.patch.set_facecolor('#F0F2F5')

ax.text(11, 14.6, 'ORACLE — Data Flow Diagram', ha='center', va='center',
        fontsize=16, fontweight='bold', color='#2C3E50')
ax.text(11, 14.1, 'Ingestion Path (top)  ·  Query Path (bottom)', ha='center',
        va='center', fontsize=10, color='#666666', style='italic')

C_IN   = '#27AE60'
C_PROC = '#2980B9'
C_STORE= '#8E44AD'
C_LLM  = '#E74C3C'
C_OUT  = '#E67E22'
C_FLOW = '#555555'
C_HIGH = '#F39C12'

def node(ax, x, y, w, h, label, color, sublabel='', fontsize=9, shape='rect'):
    if shape == 'diamond':
        dx, dy = w/2, h/2
        pts = [(x+dx,y+h),(x+w,y+dy),(x+dx,y),(x,y+dy)]
        poly = plt.Polygon(pts, facecolor=color, edgecolor='white', lw=2, zorder=3)
        ax.add_patch(poly)
        ax.text(x+dx, y+dy, label, ha='center', va='center',
                fontsize=fontsize-0.5, fontweight='bold', color='white', zorder=4)
    elif shape == 'cylinder':
        r = FancyBboxPatch((x, y+0.15), w, h-0.3, boxstyle="square,pad=0",
                           facecolor=color, edgecolor='white', lw=2, zorder=3)
        ax.add_patch(r)
        e1 = mpatches.Ellipse((x+w/2, y+h-0.15), w, 0.32,
                              facecolor=color, edgecolor='white', lw=2, zorder=4)
        e2 = mpatches.Ellipse((x+w/2, y+0.15), w, 0.32,
                              facecolor=color, edgecolor='white', lw=2, zorder=3, alpha=0.7)
        ax.add_patch(e1)
        ax.add_patch(e2)
        ax.text(x+w/2, y+h/2, label, ha='center', va='center',
                fontsize=fontsize, fontweight='bold', color='white', zorder=5)
        if sublabel:
            ax.text(x+w/2, y+h/2-0.38, sublabel, ha='center', va='center',
                    fontsize=fontsize-2, color='#EEEEEE', zorder=5)
    else:
        r = FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0.1",
                           facecolor=color, edgecolor='white', lw=2,
                           alpha=0.92, zorder=3)
        ax.add_patch(r)
        if sublabel:
            ax.text(x+w/2, y+h*0.65, label, ha='center', va='center',
                    fontsize=fontsize, fontweight='bold', color='white', zorder=4)
            ax.text(x+w/2, y+h*0.28, sublabel, ha='center', va='center',
                    fontsize=fontsize-1.5, color='#EEEEEE', zorder=4)
        else:
            ax.text(x+w/2, y+h/2, label, ha='center', va='center',
                    fontsize=fontsize, fontweight='bold', color='white', zorder=4)

def arr(ax, x1, y1, x2, y2, label='', color=C_FLOW, lw=1.8, style='->'):
    ax.annotate('', xy=(x2, y2), xytext=(x1, y1),
                arrowprops=dict(arrowstyle=style, color=color, lw=lw,
                                connectionstyle='arc3,rad=0.0'), zorder=5)
    if label:
        mx, my = (x1+x2)/2, (y1+y2)/2
        off = 0.14 if y1 == y2 else 0.05
        ax.text(mx, my+off, label, ha='center', va='bottom',
                fontsize=7, color=color, style='italic', zorder=6,
                bbox=dict(boxstyle='round,pad=0.05', facecolor='white',
                          edgecolor='none', alpha=0.85))

def section_label(ax, x, y, label, color):
    ax.text(x, y, label, fontsize=9, fontweight='bold', color=color,
            bbox=dict(boxstyle='round,pad=0.3', facecolor=color, alpha=0.15,
                      edgecolor=color, linewidth=1))

# ══════════════════════════════════════════════════════════════════════════════
# INGESTION PATH (top half, y=8..13.5)
# ══════════════════════════════════════════════════════════════════════════════
section_label(ax, 0.3, 13.1, '📥  INGESTION PATH', C_IN)
ax.plot([0.3, 21.7], [12.85, 12.85], color='#AAAAAA', lw=0.8, linestyle='--')

# Inputs
node(ax, 0.3,  10.5, 2.2, 1.2, 'Raw File\n(PDF/DOCX/HTML)', C_IN, fontsize=8.5)
node(ax, 0.3,  8.8,  2.2, 1.2, 'Raw Text', C_IN, fontsize=8.5)

# DocumentParser
node(ax, 3.0, 10.5, 2.8, 1.2, 'DocumentParser', C_PROC, 'Apache Tika\nMIME detection')
arr(ax, 2.5, 11.1, 3.0, 11.1, 'InputStream\n+ filename', C_IN)
arr(ax, 2.5, 9.4, 3.2, 10.5, 'text (shortcut)', C_IN)

# Chunker
node(ax, 6.3, 9.8, 2.8, 1.2, 'Chunker', C_PROC, '1200-char chunks\n200-char overlap')
arr(ax, 5.8, 11.0, 6.5, 11.0, 'plain text', C_PROC)
arr(ax, 6.5, 11.0, 6.5, 11.0, '', C_PROC)
arr(ax, 5.8, 10.5, 6.3, 10.5, 'plain text', C_PROC)

# Indexer (orchestrator)
node(ax, 9.8, 9.8, 2.8, 1.2, 'Indexer', '#3498DB', 'Orchestrates\npipeline', fontsize=9)
arr(ax, 9.1, 10.4, 9.8, 10.4, 'List<String>\nchunks', C_PROC)

# ONNX embedder
node(ax, 13.2, 11.0, 2.8, 1.0, 'ONNX Embedder', '#7D3C98', 'all-MiniLM-L6-v2\n384-dim', fontsize=8.5)
arr(ax, 12.6, 10.4, 13.2, 11.3, 'chunk text', '#7D3C98')

# ChromaDB
node(ax, 13.2, 9.0, 2.8, 1.5, 'ChromaDB', C_STORE, 'oracle_documents\nHNSW index', shape='cylinder')
arr(ax, 14.6, 11.0, 14.6, 10.5, 'float[384]', '#7D3C98')
arr(ax, 12.6, 10.2, 13.2, 9.8, 'upsert(id,\nembed,meta)', C_STORE)

# Lucene
node(ax, 17.5, 9.8, 2.8, 1.2, 'Lucene BM25', C_STORE, './lucene-index/\nBM25 inverted')
arr(ax, 12.6, 10.3, 17.5, 10.3, 'index(chunkId,\ndocId, content)', C_STORE)

# Response
node(ax, 19.8, 10.2, 1.9, 0.8, 'IngestResponse\n{chunksIndexed}', C_OUT, fontsize=7.5)
arr(ax, 20.3, 10.5, 19.8, 10.5, '', C_OUT)

# ══════════════════════════════════════════════════════════════════════════════
# QUERY PATH (bottom half, y=0.5..8.5)
# ══════════════════════════════════════════════════════════════════════════════
section_label(ax, 0.3, 8.35, '🔍  QUERY PATH', C_PROC)

# Input
node(ax, 0.3, 6.5, 2.2, 1.2, 'User Query\n+ sessionId', C_PROC, fontsize=8.5)

# Node 1: QueryAnalyzer
node(ax, 3.0, 6.5, 2.8, 1.2, '① QueryAnalyzer', C_LLM, 'intent + sub-queries')
arr(ax, 2.5, 7.1, 3.0, 7.1, 'query string', C_PROC)

# Node 2: MemoryChecker
node(ax, 6.3, 6.5, 2.8, 1.2, '② MemoryChecker', '#27AE60', 'check working\n+ episodic cache')
arr(ax, 5.8, 7.1, 6.3, 7.1, '{intent}', C_PROC)

# Cache hit/miss decision
node(ax, 9.0, 6.5, 2.0, 1.2, 'Cache\nHit?', C_HIGH, fontsize=8.5, shape='diamond')
arr(ax, 9.1, 7.1, 9.0, 7.1, '', C_PROC)

# Cache hit path
node(ax, 9.2, 4.8, 1.8, 0.8, 'FastResponse\n(workingMem)', C_OUT, fontsize=7.5)
arr(ax, 10.0, 6.8, 10.2, 5.6, 'YES\ncached', C_HIGH)
arr(ax, 10.2, 5.6, 9.2, 5.2, '', C_HIGH)

# Node 3: StrategyPlanner
node(ax, 11.5, 6.5, 2.8, 1.2, '③ StrategyPlanner', C_PROC, 'semantic/keyword\n/hybrid')
arr(ax, 11.0, 7.1, 11.5, 7.1, 'NO\ncache miss', C_PROC)

# Node 4: SemanticRetriever
node(ax, 0.3, 4.0, 2.8, 1.2, '④ SemanticRetriever', C_PROC, 'vector + BM25\n+ RRF fusion')
arr(ax, 5.0, 7.0, 0.5, 5.2, '{strategy}', C_PROC)
arr(ax, 0.5, 4.8, 0.5, 9.2, 'vector query', C_STORE)
arr(ax, 1.5, 4.8, 1.5, 9.6, 'BM25 query', C_STORE)
arr(ax, 2.0, 4.5, 13.2, 10.0, 'query\nvectors', '#7D3C98')

# Retrieval stores — show links back
ax.annotate('', xy=(1.7, 4.8), xytext=(13.2, 9.3),
            arrowprops=dict(arrowstyle='->', color=C_STORE, lw=1.2, linestyle='--',
                            connectionstyle='arc3,rad=-0.3'), zorder=5)
ax.text(7, 8.0, 'ranked chunks', fontsize=7, color=C_STORE, style='italic')

# Node 5: ContradictionDetector
node(ax, 3.5, 4.0, 2.8, 1.2, '⑤ ContraDetector', C_LLM, 'pairwise LLM\ncomparison (top-4)')
arr(ax, 3.1, 4.6, 3.5, 4.6, 'fusedChunks', C_PROC)

# Node 6: SynthesisAgent
node(ax, 7.0, 4.0, 2.8, 1.2, '⑥ SynthesisAgent', C_LLM, 'LLM → cited\n[DOC-x] answer')
arr(ax, 6.3, 4.6, 7.0, 4.6, '{contradictions}', C_PROC)

# Node 7: CriticAgent
node(ax, 10.5, 4.0, 2.8, 1.2, '⑦ CriticAgent', C_LLM, 'verify grounding\nmax 2 retries')
arr(ax, 9.8, 4.6, 10.5, 4.6, 'rawAnswer', C_PROC)

# Retry loop
ax.annotate('', xy=(7.0, 4.0), xytext=(10.5, 4.0),
            arrowprops=dict(arrowstyle='<-', color='#C0392B', lw=1.5,
                            connectionstyle='arc3,rad=0.7'), zorder=5)
ax.text(8.8, 3.1, 'RETRY (fail, <2)', fontsize=7, color='#C0392B',
        ha='center', style='italic', fontweight='bold')

# Node 8: ExplainabilityAgent
node(ax, 14.0, 4.0, 2.8, 1.2, '⑧ ExplainAgent', '#3498DB', 'parse [DOC-x]\nconfidence score')
arr(ax, 13.3, 4.6, 14.0, 4.6, 'critiquePassed\n=true', C_PROC)

# Node 9: MemoryConsolidator
node(ax, 14.0, 2.0, 2.8, 1.2, '⑨ MemConsolidator', '#16A085', 'Working + Episodic\n+ Semantic memory')
arr(ax, 15.4, 4.0, 15.4, 3.2, 'provenanceChain\n+ confidence', C_PROC)

# Memory writes
node(ax, 11.0, 1.5, 2.0, 0.9, 'Working\nMemory', '#27AE60', fontsize=8)
node(ax, 14.5, 0.5, 2.0, 0.9, 'ChromaDB\nEpisodic', C_STORE, fontsize=8)
node(ax, 17.0, 1.5, 2.0, 0.9, 'SQLite\nFacts', C_STORE, fontsize=8)

arr(ax, 14.0, 2.5, 12.0, 1.9, 'addTurn()', '#27AE60')
arr(ax, 15.4, 2.0, 15.4, 1.4, 'store episode', C_STORE)
arr(ax, 16.8, 2.5, 18.0, 1.9, 'storeFact()', C_STORE)

# Final output
node(ax, 19.5, 4.0, 2.2, 1.2, 'OracleResponse', C_OUT,
     '{answer\nprovenance\ntrace\nconfidence}', fontsize=8)
arr(ax, 16.8, 4.6, 19.5, 4.6, '', C_OUT)

# Groq LLM shared
node(ax, 9.0, 1.8, 2.5, 0.9, 'Groq LLM API\nllama-3.3-70b', C_LLM, fontsize=8)
arr(ax, 4.5, 4.0, 9.0, 2.3, 'LLM calls ①⑤⑥⑦', C_LLM, lw=1.2)

# ── Legend ─────────────────────────────────────────────────────────────────────
legend = [
    (C_IN,   'Input / Ingestion'),
    (C_PROC, 'Processing Node'),
    (C_LLM,  'LLM Call'),
    (C_STORE,'Storage'),
    (C_OUT,  'Output'),
    (C_HIGH, 'Decision'),
]
for i, (color, label) in enumerate(legend):
    bx = 0.4 + i*3.5
    r = FancyBboxPatch((bx, 0.15), 0.4, 0.35, boxstyle="round,pad=0.04",
                       facecolor=color, edgecolor='white', linewidth=1, zorder=3)
    ax.add_patch(r)
    ax.text(bx+0.52, 0.32, label, va='center', fontsize=8, color='#333333')

plt.tight_layout(pad=0.3)
plt.savefig('docs/diagrams/dataflow.png', dpi=150, bbox_inches='tight',
            facecolor=fig.get_facecolor())
print("dataflow.png saved")
