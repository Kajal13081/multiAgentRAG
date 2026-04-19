"""ORACLE Entity-Relationship Diagram"""
import matplotlib.pyplot as plt
import matplotlib.patches as mpatches
from matplotlib.patches import FancyBboxPatch

fig, ax = plt.subplots(figsize=(22, 13))
ax.set_xlim(0, 22)
ax.set_ylim(0, 13)
ax.axis('off')
fig.patch.set_facecolor('#F5F6FA')

ax.text(11, 12.6, 'ORACLE — Entity Relationship Diagram', ha='center', va='center',
        fontsize=15, fontweight='bold', color='#2C3E50')

C_CHROMA = '#8E44AD'
C_SQLITE = '#27AE60'
C_LUCENE = '#E67E22'
C_MEMORY = '#2980B9'
C_PK = '#C0392B'
C_FK = '#2980B9'

def er_table(ax, x, y, w, title, store_label, fields, color, pk_color=C_PK):
    line_h = 0.38
    header_h = 0.55
    fields_h = len(fields) * line_h + 0.2
    total_h = header_h + fields_h

    # Store badge
    r0 = FancyBboxPatch((x, y+total_h), w, 0.32, boxstyle="square,pad=0",
                        facecolor=color, edgecolor=color, linewidth=0, alpha=0.7, zorder=3)
    ax.add_patch(r0)
    ax.text(x+w/2, y+total_h+0.16, store_label, ha='center', va='center',
            fontsize=7, color='white', fontweight='bold', zorder=4)

    # Header
    r1 = FancyBboxPatch((x, y+fields_h), w, header_h, boxstyle="square,pad=0",
                        facecolor=color, edgecolor='#333333', linewidth=1.8, zorder=3)
    ax.add_patch(r1)
    ax.text(x+w/2, y+fields_h+header_h/2, title, ha='center', va='center',
            fontsize=9.5, fontweight='bold', color='white', zorder=4)

    # Fields
    r2 = FancyBboxPatch((x, y), w, fields_h, boxstyle="square,pad=0",
                        facecolor='white', edgecolor='#333333', linewidth=1.8, zorder=3)
    ax.add_patch(r2)

    for i, (fname, ftype, constraint) in enumerate(fields):
        fy = y + fields_h - 0.15 - i * line_h
        # Row highlight for PK
        if 'PK' in constraint:
            hr = FancyBboxPatch((x+0.02, fy-0.28), w-0.04, 0.32,
                                boxstyle="square,pad=0", facecolor='#FDEBD0',
                                edgecolor='none', zorder=3)
            ax.add_patch(hr)
        elif 'FK' in constraint:
            hr = FancyBboxPatch((x+0.02, fy-0.28), w-0.04, 0.32,
                                boxstyle="square,pad=0", facecolor='#EBF5FB',
                                edgecolor='none', zorder=3)
            ax.add_patch(hr)

        # Constraint badge
        if constraint:
            badge_color = pk_color if 'PK' in constraint else C_FK
            rb = FancyBboxPatch((x+0.06, fy-0.22), 0.35, 0.25,
                                boxstyle="round,pad=0.02", facecolor=badge_color,
                                edgecolor='none', zorder=4)
            ax.add_patch(rb)
            ax.text(x+0.235, fy-0.095, constraint, ha='center', va='center',
                    fontsize=5.5, color='white', fontweight='bold', zorder=5)
            ax.text(x+0.48, fy-0.08, fname, ha='left', va='center',
                    fontsize=7.5, color='#1A1A1A', zorder=4, fontfamily='monospace')
        else:
            ax.text(x+0.18, fy-0.08, fname, ha='left', va='center',
                    fontsize=7.5, color='#1A1A1A', zorder=4, fontfamily='monospace')

        ax.text(x+w-0.1, fy-0.08, ftype, ha='right', va='center',
                fontsize=7, color='#666666', style='italic', zorder=4)

        # Divider
        if i < len(fields)-1:
            ax.plot([x+0.05, x+w-0.05], [fy-0.28, fy-0.28], color='#DDDDDD', lw=0.7, zorder=4)

    return x+w/2, y+total_h+0.32, x+w/2, y, x, y+total_h/2, x+w, y+total_h/2

def rel_arrow(ax, x1, y1, x2, y2, label='', card_left='1', card_right='*'):
    ax.annotate('', xy=(x2, y2), xytext=(x1, y1),
                arrowprops=dict(arrowstyle='->', color='#555555', lw=1.5,
                                connectionstyle='arc3,rad=0.05'), zorder=5)
    mx, my = (x1+x2)/2, (y1+y2)/2
    if label:
        ax.text(mx, my+0.15, label, ha='center', fontsize=7.5,
                color='#444444', style='italic', zorder=6,
                bbox=dict(boxstyle='round,pad=0.1', facecolor='white',
                          edgecolor='none', alpha=0.8))
    ax.text(x1+0.12*(x2-x1), y1+0.12*(y2-y1)+0.12, card_left,
            fontsize=8, color='#C0392B', fontweight='bold', zorder=6)
    ax.text(x2-0.12*(x2-x1), y2-0.12*(y2-y1)+0.12, card_right,
            fontsize=8, color='#C0392B', fontweight='bold', zorder=6)

# ── ChromaDB Documents ────────────────────────────────────────────────────────
er_table(ax, 0.5, 6.0, 5.5, 'CHROMA_DOCUMENTS', '▶ ChromaDB  oracle_documents',
    [('id',         'String',   'PK'),
     ('embedding',  'float[384]',''),
     ('document',   'text',     ''),
     ('docId',      'String',   'FK'),
     ('docName',    'String',   ''),
    ], C_CHROMA)

# ── ChromaDB Episodic ─────────────────────────────────────────────────────────
er_table(ax, 0.5, 1.2, 5.5, 'CHROMA_EPISODIC', '▶ ChromaDB  oracle_episodic',
    [('id',         'String',   'PK'),
     ('embedding',  'float[384]',''),
     ('document',   'text',     ''),
     ('sessionId',  'String',   'FK'),
     ('docName',    'String',   ''),
    ], C_CHROMA)

# ── SQLite Facts ──────────────────────────────────────────────────────────────
er_table(ax, 7.5, 6.0, 5.5, 'SQLITE_FACTS', '▶ SQLite  oracle-semantic.db',
    [('id',           'TEXT',   'PK'),
     ('entity',       'TEXT',   ''),
     ('fact',         'TEXT',   ''),
     ('source_query', 'TEXT',   'FK'),
     ('created_at',   'TEXT',   ''),
    ], C_SQLITE)

# ── Lucene Index ──────────────────────────────────────────────────────────────
er_table(ax, 7.5, 1.2, 5.5, 'LUCENE_INDEX', '▶ Apache Lucene  ./lucene-index/',
    [('chunkId',  'StringField',  'PK'),
     ('docId',    'StringField',  'FK'),
     ('docName',  'StoredField',  ''),
     ('content',  'TextField',    ''),
    ], C_LUCENE)

# ── Working Memory ────────────────────────────────────────────────────────────
er_table(ax, 14.5, 6.0, 7.0, 'WORKING_MEMORY', '▶ JVM Heap  ConcurrentHashMap',
    [('sessionId',   'String',  'PK'),
     ('query',       'String',  ''),
     ('answer',      'String',  ''),
     ('turnIndex',   'int',     ''),
    ], C_MEMORY)

# ── Session ───────────────────────────────────────────────────────────────────
er_table(ax, 14.5, 1.8, 7.0, 'QUERY_SESSION  (conceptual)',
         '▶ Runtime context (AgentState)',
    [('sessionId',      'String',  'PK'),
     ('query',          'String',  ''),
     ('queryIntent',    'String',  ''),
     ('retrievalStrat', 'String',  ''),
     ('fusedChunks',    'List',    ''),
     ('finalAnswer',    'String',  ''),
     ('confidenceScore','double',  ''),
    ], '#2C3E50')

# ── Relationships ─────────────────────────────────────────────────────────────
rel_arrow(ax, 6.0, 8.8, 7.5, 8.8,
          label='same chunkId\n(dual-indexed)', card_left='1', card_right='1')
rel_arrow(ax, 3.3, 6.0, 3.3, 3.85,
          label='session produces\nepisodic memories', card_left='1', card_right='*')
rel_arrow(ax, 3.3, 1.2, 7.5, 3.5,
          label='episode yields\nfacts', card_left='*', card_right='*')
rel_arrow(ax, 13.0, 8.5, 14.5, 8.5,
          label='session\nstores turns', card_left='1', card_right='*')
rel_arrow(ax, 13.0, 3.5, 14.5, 5.0,
          label='query\nexecutes as', card_left='1', card_right='1')

# ── Index annotations ─────────────────────────────────────────────────────────
for text, tx, ty in [
    ('INDEX: entity (LIKE query)', 9.0, 0.5),
    ('INDEX: HNSW vector (cosine sim)', 1.5, 0.5),
    ('BM25 inverted index on content', 9.0, 0.7),
]:
    ax.text(tx, ty, f'🔍 {text}', fontsize=7.5, color='#555555', style='italic')

# ── Legend ────────────────────────────────────────────────────────────────────
for i, (color, label) in enumerate([
        (C_CHROMA,'ChromaDB'), (C_SQLITE,'SQLite'), (C_LUCENE,'Lucene'),
        (C_MEMORY,'JVM Memory'), (C_PK,'Primary Key'), (C_FK,'Foreign Key')]):
    bx = 0.5 + i*3.6
    r = FancyBboxPatch((bx, 12.0), 0.4, 0.35, boxstyle="round,pad=0.04",
                       facecolor=color, edgecolor='white', linewidth=1, zorder=3)
    ax.add_patch(r)
    ax.text(bx+0.52, 12.18, label, va='center', fontsize=8, color='#333333')

plt.tight_layout(pad=0.3)
plt.savefig('docs/diagrams/er_diagram.png', dpi=150, bbox_inches='tight',
            facecolor=fig.get_facecolor())
print("er_diagram.png saved")
