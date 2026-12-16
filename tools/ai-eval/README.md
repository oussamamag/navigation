# Évaluation de l'assistant IA (RAG)

Mesures **sans LLM juge** : on évalue la recherche (le bon document est-il retrouvé ?) et la règle de
refus, exactement comme l'application (même modèle d'embedding, distance cosinus, documents publiés,
top-k, seuil). Aucune écriture en base : uniquement des `SELECT` et des appels d'embedding.

À lancer sur le nœud de contrôle (accès `kubectl`) :

```bash
python3 eval_rag.py questions.json          # configuration de production (préfixes, seuil 0,64)
python3 experiment.py questions.json        # comparaison de 5 stratégies, en mémoire
python3 memory_eval.py followups.json       # effet de la mémoire de conversation
```

## Jeux de questions

- `questions.json` : 24 questions dont la réponse est dans les 4 documents indexés, plus 10 questions
  hors corpus (dont 4 proches du domaine aéronautique, les plus difficiles à refuser).
- `followups.json` : 8 questions de suivi (« et pendant combien de temps ? ») avec la question précédente.

## Résultats du 16/11/2026 (4 documents publiés indexés)

| Stratégie | Précision@1 | Seuil optimal | Répond (corpus) | Refuse (hors corpus) |
|---|---|---|---|---|
| Configuration d'origine (seuil 0,75, sans préfixes) | 79 % | — | **4 %** (1/24) | 100 % |
| A. Sans préfixes, seuil recalibré | 79 % | 0,615 | 88 % | 90 % |
| **B. Préfixes nomic (retenue)** | **83 %** | **0,643** | **92 %** | **90 %** |
| C. Découpage par sections | 71 % | 0,634 | 88 % | 90 % |
| D. Sections + préfixes | 83 % | 0,658 | 88 % | 90 % |
| E. D + recherche hybride (RRF) | 83 % | 0,658 | 88 % | 90 % |

Mémoire de conversation (questions de suivi) : précision@1 **38 % sans mémoire → 88 % avec mémoire**
(question précédente jointe à la question pour la recherche).

## Mesure sur l'index déployé (17/11/2026, `eval_rag.py`)

Après déploiement et réindexation automatique avec les préfixes, la mesure réelle diffère un peu de
la simulation : à 0,64, seules 7 questions hors corpus sur 10 étaient refusées. Seuil retenu : **0,65**.

| Seuil | Répond (corpus) | Refuse (hors corpus) | Précision@1 | MRR |
|---|---|---|---|---|
| 0,75 (configuration d'origine) | 1/24 (4 %) | 10/10 | — | — |
| 0,64 | 22/24 (92 %) | 7/10 | 75 % | 0,81 |
| **0,65 (retenu)** | **22/24 (92 %)** | **9/10 (90 %)** | **75 %** | **0,81** |

Mémoire de conversation sur l'index déployé : **38 % → 88 %** (identique à la simulation).

## Limites

- Petit jeu (34 + 8 questions, 4 documents) ; le seuil a été choisi sur ces mêmes questions : à
  remesurer quand le corpus grandit.
- On mesure la recherche, pas la fidélité de la réponse rédigée par le modèle (étape suivante).
- La recherche hybride n'apporte rien ici : elle n'est pas mise en production ; à retester sur un
  corpus plus grand.
