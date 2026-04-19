"""ORACLE Sequence Diagrams — Ingest, Full Query Pipeline, Critic Retry"""
import matplotlib.pyplot as plt
import matplotlib.patches as mpatches
from matplotlib.patches import FancyBboxPatch, FancyArrowPatch

def draw_sequence(ax, title, participants, messages, width, height):
    ax.set_xlim(0, width)
    ax.set_ylim(0, height)
    ax.axis('off')
    ax.set_facecolor('#F8F9FA')

    n = len(participants)
    col_w = width / (n + 1)
    positions = {p['name']: col_w * (i + 1) for i, p in enumerate(participants)}
    colors    = {p['name']: p.get('color', '#4A90D9') for p in participants}

    # ── Title bar ────────────────────────────────────────────────────────────
    title_box = FancyBboxPatch((0.1, height-0.9), width-0.2, 0.75,
                               boxstyle="round,pad=0.1", facecolor='#2C3E50',
                               edgecolor='none', zorder=3)
    ax.add_patch(title_box)
    ax.text(width/2, height-0.53, title, ha='center', va='center',
            fontsize=11, fontweight='bold', color='white', zorder=4)

    # ── Participant boxes ────────────────────────────────────────────────────
    box_h = 0.55
    lifeline_top = height - 1.1
    box_y = lifeline_top - box_h/2
    for p in participants:
        x = positions[p['name']]
        col = colors[p['name']]
        b = FancyBboxPatch((x-0.5, box_y), 1.0, box_h,
                           boxstyle="round,pad=0.06", facecolor=col,
                           edgecolor='white', linewidth=1.5, zorder=3)
        ax.add_patch(b)
        ax.text(x, box_y+box_h/2, p['name'], ha='center', va='center',
                fontsize=7.5, fontweight='bold', color='white', zorder=4,
                wrap=True)

    # ── Lifelines ───────────────────────────────────────────────────────────
    lifeline_bot = 0.5
    for p in participants:
        x = positions[p['name']]
        ax.plot([x, x], [lifeline_top-box_h, lifeline_bot],
                color='#BBBBBB', lw=1.2, linestyle='--', zorder=1)

    # ── Messages ─────────────────────────────────────────────────────────────
    y_step = (lifeline_top - box_h - lifeline_bot) / (len(messages) + 1)
    for i, msg in enumerate(messages):
        y = lifeline_top - box_h - (i+1)*y_step
        x1 = positions[msg['from']]
        x2 = positions[msg['to']]
        label = msg['label']
        is_return = msg.get('return', False)
        is_self = msg.get('self', False)
        is_note = msg.get('note', False)
        note_color = msg.get('note_color', '#FFF9C4')

        if is_note:
            note_x = positions.get(msg.get('at', msg['from']), x1)
            nb = FancyBboxPatch((note_x-1.2, y-0.2), 2.4, 0.4,
                                boxstyle="round,pad=0.05", facecolor=note_color,
                                edgecolor='#CCAA00', linewidth=1, zorder=3, alpha=0.9)
            ax.add_patch(nb)
            ax.text(note_x, y, label, ha='center', va='center',
                    fontsize=7, color='#333333', style='italic', zorder=4)
            continue

        if is_self:
            ax.annotate('', xy=(x1, y-0.2), xytext=(x1, y),
                        arrowprops=dict(arrowstyle='->', color='#444444', lw=1.2,
                                        connectionstyle='arc3,rad=0.8'), zorder=5)
            ax.text(x1+0.6, y-0.1, label, ha='left', va='center',
                    fontsize=7.2, color='#333333', zorder=4,
                    bbox=dict(boxstyle='round,pad=0.08', facecolor='white',
                              edgecolor='none', alpha=0.85))
            continue

        ls = '--' if is_return else '-'
        style = '<-' if is_return else '->'
        color = '#888888' if is_return else '#2C3E50'
        ax.annotate('', xy=(x2, y), xytext=(x1, y),
                    arrowprops=dict(arrowstyle=style, color=color, lw=1.3,
                                    linestyle=ls, connectionstyle='arc3,rad=0.0'), zorder=5)
        label_x = (x1+x2)/2
        label_y = y + 0.08
        ax.text(label_x, label_y, label, ha='center', va='bottom',
                fontsize=7.2, color=color, zorder=4,
                bbox=dict(boxstyle='round,pad=0.06', facecolor='white',
                          edgecolor='none', alpha=0.9))

        # Activation box on receiver
        if not is_return:
            ax.add_patch(FancyBboxPatch((x2-0.1, y-y_step*0.7), 0.2, y_step*0.65,
                                        boxstyle="square,pad=0", facecolor=colors[msg['to']],
                                        edgecolor='none', alpha=0.25, zorder=2))

# ──────────────────────────────────────────────────────────────────────────────
# Diagram 1: Ingestion Flow
# ──────────────────────────────────────────────────────────────────────────────
fig1, ax1 = plt.subplots(figsize=(16, 11))
draw_sequence(ax1,
    'Sequence: Document Ingestion Flow',
    [
        {'name': 'Client',          'color': '#4A90D9'},
        {'name': 'IngestController','color': '#6DB33F'},
        {'name': 'Chunker',         'color': '#E67E22'},
        {'name': 'VectorStore\n(ChromaDB)','color': '#8E44AD'},
        {'name': 'LuceneRetriever', 'color': '#E74C3C'},
        {'name': 'ONNX Embed',      'color': '#7D3C98'},
    ],
    [
        {'from':'Client','to':'IngestController','label':'POST /api/ingest/text\n{docId, docName, text}'},
        {'from':'IngestController','to':'Chunker','label':'chunk(text)'},
        {'from':'Chunker','to':'IngestController','label':'List<String> chunks (1200-char, 200 overlap)', 'return':True},
        {'from':'IngestController','to':'VectorStore\n(ChromaDB)','label':'upsert(collection, chunks)'},
        {'from':'VectorStore\n(ChromaDB)','to':'ONNX Embed','label':'embed(chunk.text) per chunk'},
        {'from':'ONNX Embed','to':'VectorStore\n(ChromaDB)','label':'float[384] vector', 'return':True},
        {'from':'VectorStore\n(ChromaDB)','to':'VectorStore\n(ChromaDB)','label':'POST /api/v2/.../upsert → ChromaDB', 'self':True},
        {'from':'VectorStore\n(ChromaDB)','to':'IngestController','label':'void (upsert complete)', 'return':True},
        {'from':'IngestController','to':'LuceneRetriever','label':'index(chunks) — BM25 write'},
        {'from':'LuceneRetriever','to':'LuceneRetriever','label':'IndexWriter.updateDocument() → FSDirectory', 'self':True},
        {'from':'LuceneRetriever','to':'IngestController','label':'void (indexed)', 'return':True},
        {'from':'IngestController','to':'Client','label':'{docId, chunksIndexed, status:"indexed"}', 'return':True},
    ],
    16, 11
)
fig1.tight_layout(pad=0.3)
fig1.savefig('docs/diagrams/sequence_ingest.png', dpi=150, bbox_inches='tight',
             facecolor='#F8F9FA')
print("sequence_ingest.png saved")

# ──────────────────────────────────────────────────────────────────────────────
# Diagram 2: Full Query Pipeline
# ──────────────────────────────────────────────────────────────────────────────
fig2, ax2 = plt.subplots(figsize=(22, 16))
draw_sequence(ax2,
    'Sequence: Full Query Pipeline (Cache Miss)',
    [
        {'name': 'Client',        'color': '#4A90D9'},
        {'name': 'QueryCtrl',     'color': '#6DB33F'},
        {'name': 'QueryAnalyzer', 'color': '#E8A838'},
        {'name': 'MemChecker',    'color': '#E8A838'},
        {'name': 'StratPlanner',  'color': '#E8A838'},
        {'name': 'Retriever',     'color': '#E8A838'},
        {'name': 'ContraDetect',  'color': '#E8A838'},
        {'name': 'Synthesis',     'color': '#E8A838'},
        {'name': 'Critic',        'color': '#E8A838'},
        {'name': 'Explain',       'color': '#E8A838'},
        {'name': 'MemConsol',     'color': '#E8A838'},
        {'name': 'Groq LLM',      'color': '#E74C3C'},
    ],
    [
        {'from':'Client','to':'QueryCtrl','label':'POST /api/query {query, sessionId}'},
        {'from':'QueryCtrl','to':'QueryAnalyzer','label':'graph.invoke(initialState)  →  node 1'},
        {'from':'QueryAnalyzer','to':'Groq LLM','label':'classify intent + decompose sub-queries'},
        {'from':'Groq LLM','to':'QueryAnalyzer','label':'{intent:"factual", subQueries:[...]}','return':True},
        {'from':'QueryAnalyzer','to':'MemChecker','label':'state: {queryIntent, subQueries}  →  node 2'},
        {'from':'MemChecker','to':'MemChecker','label':'findRelevantAnswer() → cache MISS','self':True},
        {'from':'MemChecker','to':'StratPlanner','label':'state: {workingMemoryHit:false}  →  node 3'},
        {'from':'StratPlanner','to':'Retriever','label':'state: {retrievalStrategy:"semantic"}  →  node 4'},
        {'from':'Retriever','to':'Retriever','label':'VectorStore.query() + Lucene.search() + RRF fusion','self':True},
        {'from':'Retriever','to':'ContraDetect','label':'state: {fusedChunks:[...]}  →  node 5'},
        {'from':'ContraDetect','to':'Groq LLM','label':'pairwise chunk comparison (top-4 = 6 pairs max)'},
        {'from':'Groq LLM','to':'ContraDetect','label':'{contradicts:false/true, claimA, claimB}','return':True},
        {'from':'ContraDetect','to':'Synthesis','label':'state: {contradictions:[]}  →  node 6'},
        {'from':'Synthesis','to':'Groq LLM','label':'generate cited answer from context'},
        {'from':'Groq LLM','to':'Synthesis','label':'answer with [DOC-x] inline tags','return':True},
        {'from':'Synthesis','to':'Critic','label':'state: {rawAnswer}  →  node 7'},
        {'from':'Critic','to':'Groq LLM','label':'verify every claim is grounded in context'},
        {'from':'Groq LLM','to':'Critic','label':'{passed:true, issues:[]}','return':True},
        {'from':'Critic','to':'Explain','label':'state: {critiquePassed:true}  →  node 8'},
        {'from':'Explain','to':'Explain','label':'parse [DOC-x] tags → provenanceChain + confidence','self':True},
        {'from':'Explain','to':'MemConsol','label':'state: {provenanceChain, confidence}  →  node 9'},
        {'from':'MemConsol','to':'MemConsol','label':'WorkingMemory + EpisodicMemory + SemanticMemory','self':True},
        {'from':'MemConsol','to':'QueryCtrl','label':'final AgentState','return':True},
        {'from':'QueryCtrl','to':'Client','label':'OracleResponse {answer, provenance, trace, confidence}','return':True},
    ],
    22, 16
)
fig2.tight_layout(pad=0.3)
fig2.savefig('docs/diagrams/sequence_query.png', dpi=150, bbox_inches='tight',
             facecolor='#F8F9FA')
print("sequence_query.png saved")

# ──────────────────────────────────────────────────────────────────────────────
# Diagram 3: Critic Retry Loop
# ──────────────────────────────────────────────────────────────────────────────
fig3, ax3 = plt.subplots(figsize=(14, 10))
draw_sequence(ax3,
    'Sequence: Critic Retry Loop (Self-Critique)',
    [
        {'name': 'OracleGraph',  'color': '#2C3E50'},
        {'name': 'SynthesisAgent','color': '#E8A838'},
        {'name': 'CriticAgent',  'color': '#C0392B'},
        {'name': 'Groq LLM',     'color': '#E74C3C'},
    ],
    [
        {'from':'OracleGraph','to':'SynthesisAgent','label':'execute(state)  retryCount=0'},
        {'from':'SynthesisAgent','to':'Groq LLM','label':'generate answer from context + [DOC-x] tags'},
        {'from':'Groq LLM','to':'SynthesisAgent','label':'rawAnswer (may contain hallucinations)','return':True},
        {'from':'SynthesisAgent','to':'OracleGraph','label':'{rawAnswer}','return':True},
        {'from':'OracleGraph','to':'CriticAgent','label':'execute(state)  retryCount=0'},
        {'from':'CriticAgent','to':'Groq LLM','label':'verify: is every claim grounded in fusedChunks?'},
        {'from':'Groq LLM','to':'CriticAgent','label':'{passed:false, issues:["claim X unsupported"]}','return':True},
        {'from':'CriticAgent','to':'OracleGraph','label':'{critiquePassed:false, retryCount:1}','return':True},
        {'at':'OracleGraph','note':True,'label':'Conditional edge: critiquePassed=false → route back to SynthesisAgent','note_color':'#FFF9C4','from':'OracleGraph','to':'OracleGraph'},
        {'from':'OracleGraph','to':'SynthesisAgent','label':'execute(state)  retryCount=1  +  critiqueIssues in prompt'},
        {'from':'SynthesisAgent','to':'Groq LLM','label':'improved prompt: fix listed issues'},
        {'from':'Groq LLM','to':'SynthesisAgent','label':'grounded answer with citations','return':True},
        {'from':'SynthesisAgent','to':'OracleGraph','label':'{rawAnswer (improved)}','return':True},
        {'from':'OracleGraph','to':'CriticAgent','label':'execute(state)  retryCount=1'},
        {'from':'CriticAgent','to':'Groq LLM','label':'verify grounding again'},
        {'from':'Groq LLM','to':'CriticAgent','label':'{passed:true, issues:[]}','return':True},
        {'from':'CriticAgent','to':'OracleGraph','label':'{critiquePassed:true, retryCount:2}','return':True},
        {'at':'OracleGraph','note':True,'label':'Conditional edge: critiquePassed=true → route to ExplainabilityAgent','note_color':'#E8F8E8','from':'OracleGraph','to':'OracleGraph'},
    ],
    14, 10
)
fig3.tight_layout(pad=0.3)
fig3.savefig('docs/diagrams/sequence_critic_retry.png', dpi=150, bbox_inches='tight',
             facecolor='#F8F9FA')
print("sequence_critic_retry.png saved")
