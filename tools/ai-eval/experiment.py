#!/usr/bin/env python3
"""Expériences hors ligne sur la recherche RAG (aucune écriture en base).

Relit le texte des documents publiés indexés, le redécoupe et le ré-embarque EN MÉMOIRE
selon plusieurs stratégies, puis compare :
  - précision@1 : le bon document est-il classé premier ?
  - MRR ;
  - séparation : meilleure similarité des questions du corpus vs hors corpus,
    et meilleur seuil (exactitude équilibrée entre « répondre » et « refuser »).

Stratégies :
  A. actuel     : 1 passage = document entier, sans préfixe (ce que fait l'application)
  B. préfixes   : idem + « search_query: » / « search_document: » (recommandé par nomic)
  C. paragraphes: découpage par section (≈ 300-500 caractères), sans préfixe
  D. para+préf. : découpage par section + préfixes
  E. hybride    : D + fusion RRF avec la recherche plein texte (mots-clés)
Usage : python3 experiment.py questions.json
"""
import json
import math
import re
import sys

from eval_rag import NS, embed, ollama_url, psql

MODEL = "nomic-embed-text"


def cos(a, b):
    dot = sum(x * y for x, y in zip(a, b))
    return dot / (math.sqrt(sum(x * x for x in a)) * math.sqrt(sum(y * y for y in b)))


def paragraphs(text, max_len=600):
    # Coupe sur les titres numérotés (« 1. », « 2.1 ») ; regroupe les morceaux trop courts.
    parts = re.split(r"\n(?=\d+(?:\.\d+)?\.?\s)", text)
    out, cur = [], ""
    for p in parts:
        p = p.strip()
        if not p:
            continue
        if len(cur) + len(p) < max_len:
            cur = (cur + "\n" + p).strip()
        else:
            if cur:
                out.append(cur)
            cur = p
    if cur:
        out.append(cur)
    return out


def keyword_scores(question, chunks):
    """Score mots-clés très simple côté Python : recouvrement de lemmes PostgreSQL (dictionnaire français)."""
    rows = psql("select array_to_string(tsvector_to_array(to_tsvector('french', "
                + "'" + question.replace("'", "''") + "')), ' ');")
    qterms = set(rows[0][0].split()) if rows and rows[0] and rows[0][0] else set()
    scores = []
    for c in chunks:
        scores.append(len(qterms & c["terms"]))
    return scores


def run(name, items, qvecs, chunks, hybrid=False):
    inc_best, out_best, p1, rr = [], [], 0, 0.0
    for it, qv in zip(items, qvecs):
        sims = [cos(qv, c["vec"]) for c in chunks]
        order = sorted(range(len(chunks)), key=lambda i: -sims[i])
        if hybrid:
            ks = keyword_scores(it["q"], chunks)
            korder = sorted(range(len(chunks)), key=lambda i: -ks[i])
            rrf = {}
            for r, i in enumerate(order, 1):
                rrf[i] = rrf.get(i, 0) + 1 / (60 + r)
            for r, i in enumerate(korder, 1):
                if ks[i] > 0:
                    rrf[i] = rrf.get(i, 0) + 1 / (60 + r)
            order = sorted(rrf, key=lambda i: -rrf[i])
        best = max(sims)
        docs_ranked = []
        for i in order:
            if chunks[i]["doc"] not in docs_ranked:
                docs_ranked.append(chunks[i]["doc"])
        if it["expected"]:
            inc_best.append(best)
            rank = docs_ranked.index(it["expected"]) + 1
            p1 += rank == 1
            rr += 1 / rank
        else:
            out_best.append(best)
    n = len(inc_best)
    # Meilleur seuil : maximise (taux de réponses correctes + taux de refus corrects) / 2.
    cands = sorted(set(round(x, 3) for x in inc_best + out_best))
    best_t, best_bal = None, -1
    for t in cands:
        ans = sum(b >= t for b in inc_best) / n
        ref = sum(b < t for b in out_best) / len(out_best)
        if (ans + ref) / 2 > best_bal:
            best_t, best_bal, best_ans, best_ref = t, (ans + ref) / 2, ans, ref
    print(f"{name:<14} P@1={p1 / n:.3f}  MRR={rr / n:.3f}  "
          f"corpus min/moy={min(inc_best):.3f}/{sum(inc_best) / n:.3f}  "
          f"hors corpus moy/max={sum(out_best) / len(out_best):.3f}/{max(out_best):.3f}  "
          f"seuil optimal={best_t:.3f} → répond {best_ans:.0%}, refuse {best_ref:.0%}")
    return {"name": name, "p1": p1 / n, "mrr": rr / n, "threshold": best_t,
            "answer_rate": best_ans, "refusal_rate": best_ref}


def main():
    items = json.load(open(sys.argv[1], encoding="utf-8"))["questions"]
    base = ollama_url()
    docs = psql("""select d.title, replace(replace(v.content, chr(10), '\\n'), '|', '/')
                   from vector_store v join documents d on d.id::text = v.metadata->>'documentId'
                   where d.validation_state = 'PUBLISHED';""")
    docs = [(t, c.replace("\\n", "\n")) for t, c in docs]
    print(f"{len(docs)} documents indexés, {len(items)} questions", file=sys.stderr)

    def build(split, prefix):
        chunks = []
        for title, text in docs:
            for p in (paragraphs(text) if split else [text]):
                v = embed(base, MODEL, ("search_document: " if prefix else "") + p)
                terms = psql("select array_to_string(tsvector_to_array(to_tsvector('french', '"
                             + p.replace("'", "''") + "')), ' ');")
                chunks.append({"doc": title, "vec": v, "terms": set(terms[0][0].split()) if terms else set()})
        return chunks

    q_plain = [embed(base, MODEL, it["q"]) for it in items]
    q_pref = [embed(base, MODEL, "search_query: " + it["q"]) for it in items]

    whole_plain, whole_pref = build(False, False), build(False, True)
    para_plain, para_pref = build(True, False), build(True, True)
    print(f"Découpage par sections : {len(para_plain)} passages", file=sys.stderr)

    res = [
        run("A actuel", items, q_plain, whole_plain),
        run("B préfixes", items, q_pref, whole_pref),
        run("C sections", items, q_plain, para_plain),
        run("D sect+préf", items, q_pref, para_pref),
        run("E D+hybride", items, q_pref, para_pref, hybrid=True),
    ]
    print(json.dumps(res, ensure_ascii=False))


if __name__ == "__main__":
    main()
