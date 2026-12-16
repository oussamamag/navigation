# Overlay kubeadm

Overlay pour le cluster kubeadm mono-nœud (VM Ubuntu sur VMware).

- **Images** : `khouloud01/navigation-backend` et `khouloud01/navigation-frontend` sur Docker Hub.
  Elles doivent être reconstruites et republiées depuis le code actuel avant le déploiement.
- **Accès** : l'ingress est `navigation.local`. Sur Windows, ajouter dans
  `C:\Windows\System32\drivers\etc\hosts` la ligne `192.168.174.128 navigation.local`, puis
  ouvrir `http://navigation.local:32008` (port NodePort de l'ingress-nginx).
- **Démonstration** : les comptes de démonstration sont activés (`NAVIGATION_SEED_ENABLED=true`).
  Ne pas utiliser cet overlay en production.

Vérification du rendu, sans rien appliquer :
```
kubectl kustomize deploy/overlays/kubeadm
```

## Composants déployés

Cœur de l'application uniquement : PostgreSQL (StatefulSet), backend, frontend, ingress,
sauvegarde quotidienne (CronJob). Ollama, Prometheus et Grafana sont retirés par
`remove-optional.yaml`, car la VM a 5 Go de RAM.

Ordre conseillé pour les ajouter, un à la fois, en mesurant la mémoire (`free -h`) :
1. Prometheus et Grafana (supervision demandée par le cahier, §17) ;
2. Ollama, pour l'assistant IA (sans lui, l'assistant ne répond pas, le reste fonctionne).
