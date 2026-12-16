#!/usr/bin/env python3
"""Mesure de la mémoire de conversation sur la recherche (aucune écriture en base).

Pour chaque question de suivi (« et pendant combien de temps ? »), compare la recherche :
  - question seule (sans mémoire) ;
  - question précédente + question (ce que fait RagService.stream avec un fil de conversation).
Configuration identique à la production : préfixes nomic, passages = documents publiés indexés,
seuil 0,65. Mesures : précision@1 et taux de réponse (meilleure similarité ≥ seuil).
Usage : python3 memory_eval.py followups.json [--threshold 0.65]
"""
import argparse
import json

from eval_rag import embed, ollama_url, psql
from experiment import MODEL, cos


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("questions")
    ap.add_argument("--threshold", type=float, default=0.65)
    a = ap.parse_args()
    items = json.load(open(a.questions, encoding="utf-8"))["questions"]
    base = ollama_url()
    docs = psql("""select d.title, replace(replace(v.content, chr(10), '\\n'), '|', '/')
                   from vector_store v join documents d on d.id::text = v.metadata->>'documentId'
                   where d.validation_state = 'PUBLISHED';""")
    chunks = []
    for title, text in docs:
        text = text.replace("\\n", "\n")
        if text.startswith("search_document: "):
            text = text[len("search_document: "):]
        chunks.append((title, embed(base, MODEL, "search_document: " + text)))

    def run(label, build):
        p1 = answered = 0
        for it in items:
            qv = embed(base, MODEL, "search_query: " + build(it))
            sims = sorted(((cos(qv, v), t) for t, v in chunks), reverse=True)
            ok = sims[0][1] == it["expected"]
            p1 += ok
            answered += sims[0][0] >= a.threshold
            print(f"  [{'OK' if ok else 'XX'}] sim={sims[0][0]:.3f} {build(it)!r}")
        n = len(items)
        print(f"{label}: précision@1={p1 / n:.0%}  répond={answered / n:.0%}\n")

    print("=== Sans mémoire (question seule) ===")
    run("sans mémoire", lambda it: it["q"])
    print("=== Avec mémoire (question précédente + question) ===")
    run("avec mémoire", lambda it: it["previous"] + "\n" + it["q"])


if __name__ == "__main__":
    main()
