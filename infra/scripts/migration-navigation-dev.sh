#!/usr/bin/env bash
# Migration vers le dépôt GitOps séparé (navigation-gitops) et le namespace navigation-dev
# (cahier des charges DevOps, sections 5 et 6). À lancer sur le NŒUD DE CONTRÔLE, depuis la racine
# d'un clone du dépôt applicatif, quand aucune PipelineRun n'est en cours.
#
#   bash infra/scripts/migration-navigation-dev.sh
#
# Jetons GitHub demandés (saisis sans affichage, jamais écrits sur le disque) :
#   - jeton A, LECTURE : celui d'ArgoCD et de Tekton (github-creds). Dans GitHub, ajouter le dépôt
#     navigation-gitops à ses « Repository access » (la valeur du jeton ne change pas).
#   - jeton B, ÉCRITURE : nouveau jeton fine-grained limité à navigation-gitops,
#     « Contents : Read and write ». Utilisé uniquement par la tâche Tekton update-gitops.
#
# ATTENTION : l'étape 5 supprime l'ancienne application (namespace navigation) et ses volumes.
# Une sauvegarde SQL est faite juste avant dans ~/navigation-avant-migration.sql.
set -euo pipefail

etape() { printf '\n== %s\n' "$*"; }
confirmer() { read -r -p "$1 [o/N] " r; [ "$r" = "o" ] || { echo "Arrêt."; exit 1; }; }

[ -f infra/tekton/kubeadm/task-update-gitops.yaml ] || { echo "Lancer depuis la racine du dépôt Navigation." >&2; exit 1; }
if kubectl -n tekton-pipelines get pipelinerun -o jsonpath='{range .items[*]}{.status.conditions[0].status}{"\n"}{end}' | grep -q Unknown; then
  echo "Une PipelineRun est en cours : attendre sa fin." >&2; exit 1
fi

etape "1. Tekton : tâches, pipeline et modèle du webhook"
kubectl apply -f infra/tekton/kubeadm/task-kaniko-build.yaml
kubectl apply -f infra/tekton/kubeadm/task-update-gitops.yaml
kubectl apply -f infra/tekton/kubeadm/pipeline.yaml
kubectl apply -f infra/tekton/kubeadm/triggers/trigger-template.yaml

etape "2. Secret gitops-creds (jeton B, écriture sur navigation-gitops)"
read -r -s -p "Jeton B : " GHB; echo
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: token $GHB" https://api.github.com/repos/khouloudby/navigation-gitops)
[ "$code" = 200 ] || { echo "Jeton B refusé par GitHub (HTTP $code)." >&2; exit 1; }
kubectl -n tekton-pipelines create secret generic gitops-creds \
  --from-literal=username=khouloudby --from-literal=password="$GHB" \
  --dry-run=client -o yaml | kubectl apply -f -
unset GHB

etape "3. Accès d'ArgoCD au dépôt navigation-gitops (jeton A, lecture)"
read -r -s -p "Jeton A : " GHA; echo
code=$(curl -s -o /dev/null -w '%{http_code}' -H "Authorization: token $GHA" https://api.github.com/repos/khouloudby/navigation-gitops)
[ "$code" = 200 ] || { echo "Jeton A sans accès à navigation-gitops (HTTP $code) : l'ajouter dans GitHub." >&2; exit 1; }
kubectl -n argocd create secret generic navigation-gitops-repo \
  --from-literal=type=git --from-literal=url=https://github.com/khouloudby/navigation-gitops.git \
  --from-literal=username=khouloudby --from-literal=password="$GHA" \
  --dry-run=client -o yaml \
  | kubectl label --local -f - argocd.argoproj.io/secret-type=repository -o yaml \
  | kubectl apply -f -
unset GHA

etape "4. Namespace navigation-dev et secrets applicatifs (hors de Git)"
kubectl create namespace navigation-dev --dry-run=client -o yaml | kubectl apply -f -
if ! kubectl -n navigation-dev get secret backend-secret >/dev/null 2>&1; then
  read -r -s -p "Mot de passe PostgreSQL (nouveau) : " PGPW; echo
  read -r -s -p "Mot de passe Grafana (nouveau) : " GFPW; echo
  JWT=$(openssl rand -base64 48 | tr -d '\n')
  TOTP=$(openssl rand -base64 48 | tr -d '\n')
  kubectl -n navigation-dev create secret generic postgres-secret --from-literal=POSTGRES_PASSWORD="$PGPW"
  kubectl -n navigation-dev create secret generic backend-secret \
    --from-literal=NAVIGATION_DB_PASSWORD="$PGPW" --from-literal=NAVIGATION_JWT_SECRET="$JWT" \
    --from-literal=NAVIGATION_TOTP_ENCRYPTION_KEY="$TOTP" \
    --from-literal=OPENAI_API_KEY="" --from-literal=ANTHROPIC_API_KEY=""
  kubectl -n navigation-dev create secret generic grafana-secret --from-literal=GRAFANA_PASSWORD="$GFPW"
  unset PGPW GFPW JWT TOTP
else
  echo "Secrets déjà présents : conservés."
fi

etape "5. Retrait de l'ancienne application (namespace navigation)"
if kubectl get namespace navigation >/dev/null 2>&1; then
  kubectl -n navigation exec postgres-0 -- pg_dump -U navigation navigation > ~/navigation-avant-migration.sql \
    && echo "Sauvegarde : ~/navigation-avant-migration.sql ($(du -h ~/navigation-avant-migration.sql | cut -f1))"
  confirmer "Supprimer l'Application navigation-kubeadm et le namespace navigation (volumes compris) ?"
  kubectl -n argocd delete application navigation-kubeadm --ignore-not-found
  kubectl delete namespace navigation --wait=true --timeout=5m
fi

etape "6. Application ArgoCD navigation-dev"
kubectl apply -f infra/argocd/kubeadm/application-dev.yaml
kubectl -n argocd annotate application navigation-dev argocd.argoproj.io/refresh=normal --overwrite

etape "7. Vérification (le backend met ~70 s à démarrer)"
for i in $(seq 1 30); do
  st=$(kubectl -n argocd get application navigation-dev -o jsonpath='{.status.sync.status} {.status.health.status}' 2>/dev/null || true)
  echo "  $st"
  [ "$st" = "Synced Healthy" ] && break
  sleep 10
done
kubectl -n navigation-dev get pods -o wide
echo
echo "Terminé. Accès : http://navigation.local:32008 (Ingress, NodePort 32008)."
