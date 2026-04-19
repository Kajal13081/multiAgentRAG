"""ORACLE System Architecture Diagram"""
import matplotlib.pyplot as plt
import matplotlib.patches as mpatches
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch

fig, ax = plt.subplots(1, 1, figsize=(20, 14))
ax.set_xlim(0, 20)
ax.set_ylim(0, 14)
ax.axis('off')
fig.patch.set_facecolor('#F8F9FA')

# ── Color palette ────────────────────────────────────────────────────────────
C_CLIENT   = '#4A90D9'
C_SPRING   = '#6DB33F'
C_AGENT    = '#E8A838'
C_STORAGE  = '#9B59B6'
C_EXTERNAL = '#E74C3C'
C_MEM      = '#1ABC9C'
C_ARROW    = '#555555'
C_BG_LIGHT = '#FFFFFF'

def box(ax, x, y, w, h, label, sublabel='', color='#4A90D9', fontsize=10, alpha=0.9):
    r = FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0.08",
                       facecolor=color, edgecolor='white', linewidth=1.5, alpha=alpha, zorder=3)
    ax.add_patch(r)
    if sublabel:
        ax.text(x+w/2, y+h*0.62, label, ha='center', va='center',
                fontsize=fontsize, fontweight='bold', color='white', zorder=4)
        ax.text(x+w/2, y+h*0.28, sublabel, ha='center', va='center',
                fontsize=fontsize-2, color='#EEEEEE', zorder=4)
    else:
        ax.text(x+w/2, y+h/2, label, ha='center', va='center',
                fontsize=fontsize, fontweight='bold', color='white', zorder=4)

def group_box(ax, x, y, w, h, label, color='#DDDDDD', fontsize=9):
    r = FancyBboxPatch((x, y), w, h, boxstyle="round,pad=0.15",
                       facecolor=color, edgecolor='#AAAAAA', linewidth=1.5, alpha=0.25, zorder=1)
    ax.add_patch(r)
    ax.text(x+0.15, y+h-0.28, label, ha='left', va='top',
            fontsize=fontsize, fontweight='bold', color='#444444', zorder=2)

def arrow(ax, x1, y1, x2, y2, label='', color='#555555', style='->', lw=1.5):
    ax.annotate('', xy=(x2, y2), xytext=(x1, y1),
                arrowprops=dict(arrowstyle=style, color=color, lw=lw,
                                connectionstyle='arc3,rad=0.0'), zorder=5)
    if label:
        mx, my = (x1+x2)/2, (y1+y2)/2
        ax.text(mx, my+0.12, label, ha='center', va='bottom',
                fontsize=7, color=color, style='italic', zorder=6)

# ── Title ─────────────────────────────────────────────────────────────────────
ax.text(10, 13.5, 'ORACLE — Multi-Agent RAG System Architecture',
        ha='center', va='center', fontsize=16, fontweight='bold', color='#222222')

# ── Client ────────────────────────────────────────────────────────────────────
box(ax, 0.4, 10.5, 2.2, 1.2, 'Client', 'curl / UI', color=C_CLIENT)

# ── Spring Boot boundary ───────────────────────────────────────────────────────
group_box(ax, 3.0, 5.5, 8.5, 7.5, 'Spring Boot Application  :8080', color='#6DB33F')

box(ax, 3.4, 11.5, 2.8, 1.0, 'QueryController', 'POST /api/query', color=C_SPRING, fontsize=9)
box(ax, 6.6, 11.5, 2.8, 1.0, 'IngestController', 'POST /api/ingest/*', color=C_SPRING, fontsize=9)

box(ax, 3.4, 10.0, 2.8, 1.0, 'OracleGraph', 'LangGraph4J StateGraph', color='#3A7D3A', fontsize=9)
box(ax, 6.6, 10.0, 2.8, 1.0, 'Ingestion Pipeline', 'Parser→Chunker→Indexer', color='#3A7D3A', fontsize=9)

# ── Agent Pipeline ─────────────────────────────────────────────────────────────
group_box(ax, 3.0, 5.7, 8.5, 3.8, 'Agent Pipeline (9 nodes)', color='#E8A838')

agents = [
    ('QueryAnalyzer', 3.2, 8.0),
    ('MemoryChecker', 4.8, 8.0),
    ('StrategyPlanner', 6.4, 8.0),
    ('SemanticRetriever', 8.0, 8.0),
    ('ContradictionDetector', 3.2, 6.6),
    ('SynthesisAgent', 5.2, 6.6),
    ('CriticAgent', 7.0, 6.6),
    ('ExplainabilityAgent', 3.2, 5.9),
    ('MemoryConsolidator', 5.8, 5.9),
]
for name, ax_x, ay in agents:
    w = 1.5 if len(name) > 14 else 1.4
    box(ax, ax_x, ay, w, 0.6, name, color=C_AGENT, fontsize=7)

# Agent flow arrows (simplified)
arrow(ax, 4.65, 8.3, 4.8, 8.3, color=C_ARROW)
arrow(ax, 6.25, 8.3, 6.4, 8.3, color=C_ARROW)
arrow(ax, 7.95, 8.3, 8.0, 8.3, color=C_ARROW)
arrow(ax, 5.0, 8.0, 4.4, 7.25, color=C_ARROW)
arrow(ax, 6.4, 7.25, 7.0, 7.25, color=C_ARROW)
arrow(ax, 8.45, 7.25, 8.0, 7.25, color=C_ARROW)
arrow(ax, 4.7, 6.9, 4.7, 6.55, color=C_ARROW)

# ── External Storage boundary ──────────────────────────────────────────────────
group_box(ax, 12.0, 3.5, 7.5, 9.5, 'Storage & External Services', color='#9B59B6')

box(ax, 12.3, 11.5, 3.0, 1.0, 'Groq API', 'llama-3.3-70b-versatile', color=C_EXTERNAL, fontsize=9)
box(ax, 15.7, 11.5, 3.0, 1.0, 'ONNX Embeddings', 'all-MiniLM-L6-v2 (local)', color='#7D3C98', fontsize=9)

box(ax, 12.3, 9.8, 3.0, 1.2, 'ChromaDB  :8000', 'oracle_documents\noracle_episodic', color=C_STORAGE, fontsize=9)
box(ax, 15.7, 9.8, 3.0, 1.2, 'Lucene Index', './lucene-index/\n(BM25 inverted)', color=C_STORAGE, fontsize=9)

box(ax, 12.3, 8.0, 3.0, 1.2, 'SQLite', 'oracle-semantic.db\nentity-fact store', color=C_STORAGE, fontsize=9)
box(ax, 15.7, 8.0, 3.0, 1.2, 'Working Memory', 'ConcurrentHashMap\nsession store', color=C_MEM, fontsize=9)

box(ax, 12.3, 5.5, 6.4, 1.5, 'Spring Boot :8080', 'OracleConfig: ChatModel + EmbeddingModel + RestTemplate', color='#2E6DA4', fontsize=9)

# ── Arrows: Client → Controllers ─────────────────────────────────────────────
arrow(ax, 2.6, 11.1, 3.4, 11.9, 'POST /api/query', color=C_CLIENT, lw=2)
arrow(ax, 2.6, 11.0, 6.6, 11.9, 'POST /api/ingest/*', color=C_CLIENT, lw=2)

# ── Arrows: Spring → Agents ──────────────────────────────────────────────────
arrow(ax, 4.8, 10.0, 4.8, 8.65, color=C_SPRING, lw=1.8)
arrow(ax, 7.0, 10.0, 7.0, 8.65, color=C_SPRING, lw=1.8)

# ── Arrows: Agents → Storage ─────────────────────────────────────────────────
arrow(ax, 11.5, 7.9, 12.3, 10.2, 'LLM calls', color=C_EXTERNAL, lw=1.5)
arrow(ax, 11.5, 8.0, 12.3, 9.9, 'vector search', color=C_STORAGE, lw=1.5)
arrow(ax, 11.5, 7.7, 15.7, 10.0, 'BM25 search', color=C_STORAGE, lw=1.5)
arrow(ax, 11.5, 7.3, 12.3, 8.5, 'store facts', color=C_STORAGE, lw=1.5)
arrow(ax, 11.5, 7.5, 15.7, 8.4, 'session turns', color=C_MEM, lw=1.5)
arrow(ax, 11.5, 8.1, 15.7, 11.9, 'embed text', color='#7D3C98', lw=1.5)

# ── Legend ────────────────────────────────────────────────────────────────────
legend_items = [
    (C_CLIENT, 'Client'),
    (C_SPRING, 'Spring Boot'),
    (C_AGENT,  'Agent Node'),
    (C_STORAGE,'Storage'),
    (C_EXTERNAL,'External API'),
    (C_MEM,    'Memory'),
]
for i, (color, label) in enumerate(legend_items):
    bx = 0.4 + i * 3.2
    r = FancyBboxPatch((bx, 0.2), 0.4, 0.4, boxstyle="round,pad=0.05",
                       facecolor=color, edgecolor='white', linewidth=1, zorder=3)
    ax.add_patch(r)
    ax.text(bx+0.55, 0.4, label, va='center', fontsize=8, color='#333333')

plt.tight_layout(pad=0.3)
plt.savefig('docs/diagrams/architecture.png', dpi=150, bbox_inches='tight',
            facecolor=fig.get_facecolor())
print("architecture.png saved")
