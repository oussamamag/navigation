#!/usr/bin/env python3
"""Évaluation de la recherche RAG de Navigation, sans LLM juge.

Reproduit la recherche de l'application (DocumentIndexer.search) :
  - embedding de la question par le même modèle Ollama (nomic-embed-text) ;
  - similarité cosinus dans pgvector (1 - distance <=>), documents PUBLISHED uniquement ;
  - préfixe « search_query: » devant la question (nomic-embed-text) ;
  - top-k = 4, seuil de similarité 0,65 (en dessous : refus).

Mesures :
  - rappel@k : le document attendu est-il parmi les k passages retenus ?
  - MRR : 1 / rang du document attendu (0 s'il est absent) ;
  - refus corrects : questions hors corpus pour lesquelles rien ne dépasse le seuil ;
  - refus à tort : questions du corpus pour lesquelles rien ne dépasse le seuil ;
  - balayage du seuil (0,50 à 0,90) pour justifier la valeur retenue.

Mode « hybrid » : fusion RRF (Reciprocal Rank Fusion) du classement par le sens et du
classement par mots-clés (recherche plein texte PostgreSQL, dictionnaire français).

À lancer sur le nœud de contrôle (accès kubectl) :
  python3 eval_rag.py questions.json [--mode vector|hybrid|both] [--k 4] [--threshold 0.75]
Aucune écriture : uniquement des SELECT et des appels d'embedding.
"""
import argparse
import json
import subprocess
import sys
import urllib.request

NS = "navigation-dev"


def sh(cmd, inp=None):
    return subprocess.run(cmd, input=inp, capture_output=True, text=True, check=True).stdout


def ollama_url():
    ip = sh(["kubectl", "-n", NS, "get", "svc", "ollama", "-o", "jsonpath={.spec.clusterIP}"]).strip()
    return f"http://{ip}:11434"


def embed(base, model, text):
    req = urllib.request.Request(
        f"{base}/api/embed",
        data=json.dumps({"model": model, "input": text}).encode(),
        headers={"Content-Type": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.load(r)["embeddings"][0]


def psql(sql):
    cmd = ["kubectl", "-n", NS, "exec", "-i", "postgres-0", "--", "sh", "-c",
           'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -At -F "|" -v ON_ERROR_STOP=1']
    return [line.split("|") for line in sh(cmd, sql).splitlines() if line.strip()]


def lit(s):
    return "'" + s.replace("'", "''") + "'"


PUBLISHED = """
  join documents d on d.id::text = v.metadata->>'documentId'
  where d.validation_state = 'PUBLISHED'
"""


def vector_ranking(vec, pool):
    v = "'[" + ",".join(f"{x:.7f}" for x in vec) + "]'::vector"
    rows = psql(f"""
      select d.title, 1 - (v.embedding <=> {v}) as sim
      from vector_store v {PUBLISHED}
      order by v.embedding <=> {v} limit {pool};""")
    return [(t, float(s)) for t, s in rows]


def keyword_ranking(question, pool):
    rows = psql(f"""
      select d.title, ts_rank(to_tsvector('french', v.content), websearch_to_tsquery('french', {lit(question)})) as r
      from vector_store v {PUBLISHED}
        and to_tsvector('french', v.content) @@ websearch_to_tsquery('french', {lit(question)})
      order by r desc limit {pool};""")
    return [(t, float(r)) for t, r in rows]


def keyword_ranking_any(question, pool):
    """Mots-clés en OU : websearch_to_tsquery exige tous les mots, trop strict pour une question."""
    rows = psql(f"""
      with q as (
        select nullif(array_to_string(tsvector_to_array(to_tsvector('french', {lit(question)})), ' | '), '') as terms)
      select d.title, ts_rank(to_tsvector('french', v.content), to_tsquery('french', q.terms)) as r
      from q, vector_store v {PUBLISHED}
        and q.terms is not null
        and to_tsvector('french', v.content) @@ to_tsquery('french', q.terms)
      order by r desc limit {pool};""")
    return [(t, float(r)) for t, r in rows]


def retrieve(mode, question, vec, k, threshold, rrf_k=60):
    """Retourne (titres retenus dans l'ordre, meilleure similarité cosinus)."""
    vrank = vector_ranking(vec, max(k * 3, 10))
    best = vrank[0][1] if vrank else 0.0
    if mode == "vector":
        return [t for t, s in vrank if s >= threshold][:k], best
    # hybrid : on garde la règle de refus sur le sens (seuil), puis on reclasse par RRF.
    if best < threshold:
        return [], best
    krank = keyword_ranking_any(question, max(k * 3, 10))
    scores = {}
    for rank, (t, s) in enumerate(vrank, 1):
        if s >= threshold:
            scores[t] = scores.get(t, 0) + 1 / (rrf_k + rank)
    for rank, (t, _) in enumerate(krank, 1):
        scores[t] = scores.get(t, 0) + 1 / (rrf_k + rank)
    return [t for t, _ in sorted(scores.items(), key=lambda x: -x[1])][:k], best


def evaluate(mode, items, vecs, k, threshold, verbose=True):
    inc = [(it, v) for it, v in zip(items, vecs) if it["expected"]]
    out = [(it, v) for it, v in zip(items, vecs) if not it["expected"]]
    hits, rr, wrong_refusals, details = 0, 0.0, 0, []
    for it, v in inc:
        got, best = retrieve(mode, it["q"], v, k, threshold)
        rank = got.index(it["expected"]) + 1 if it["expected"] in got else 0
        hits += rank > 0
        rr += 1 / rank if rank else 0
        wrong_refusals += not got
        details.append(("OK " if rank == 1 else f"r{rank}" if rank else "XX", f"{best:.3f}", it["q"]))
    correct_refusals = 0
    for it, v in out:
        got, best = retrieve(mode, it["q"], v, k, threshold)
        correct_refusals += not got
        details.append(("REF" if not got else "!! ", f"{best:.3f}", it["q"]))
    res = {
        "mode": mode, "k": k, "threshold": threshold,
        "questions_corpus": len(inc), "questions_hors_corpus": len(out),
        "rappel@k": round(hits / len(inc), 3),
        "precision@1": round(sum(1 for d in details[:len(inc)] if d[0] == "OK ") / len(inc), 3),
        "MRR": round(rr / len(inc), 3),
        "refus_corrects": f"{correct_refusals}/{len(out)}",
        "refus_a_tort": f"{wrong_refusals}/{len(inc)}",
    }
    if verbose:
        for d in details:
            print(f"  [{d[0]}] sim={d[1]}  {d[2]}")
    return res


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("questions")
    ap.add_argument("--mode", default="both", choices=["vector", "hybrid", "both"])
    ap.add_argument("--k", type=int, default=4)
    ap.add_argument("--threshold", type=float, default=0.65)
    ap.add_argument("--query-prefix", default="search_query: ",
                    help="préfixe nomic de la question (\"\" pour reproduire l'ancien comportement)")
    ap.add_argument("--model", default="nomic-embed-text")
    a = ap.parse_args()

    items = json.load(open(a.questions, encoding="utf-8"))["questions"]
    base = ollama_url()
    print(f"Embedding de {len(items)} questions avec {a.model}…", file=sys.stderr)
    vecs = [embed(base, a.model, a.query_prefix + it["q"]) for it in items]

    results = []
    for mode in (["vector", "hybrid"] if a.mode == "both" else [a.mode]):
        print(f"\n=== Mode {mode} (k={a.k}, seuil={a.threshold}) ===")
        results.append(evaluate(mode, items, vecs, a.k, a.threshold))

    print("\n=== Balayage du seuil (mode vector) ===")
    print("seuil  rappel@k  refus_corrects  refus_a_tort")
    for t in [0.50, 0.55, 0.60, 0.65, 0.70, 0.72, 0.75, 0.78, 0.80, 0.85, 0.90]:
        r = evaluate("vector", items, vecs, a.k, t, verbose=False)
        print(f"{t:.2f}   {r['rappel@k']:.3f}     {r['refus_corrects']:>6}          {r['refus_a_tort']:>6}")

    print("\n=== Résumé ===")
    print(json.dumps(results, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
