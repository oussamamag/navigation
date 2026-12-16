# Tekton sur le cluster kubeadm

Pipeline de build et de publication, adapté au cluster kubeadm (dépôt privé, images Docker Hub,
tag unique par commit). Les fichiers d'origine (minikube) restent dans `infra/tekton/`.

Flux complet : push → webhook → `clone` → `run-frontend-checks` et `build-backend` (tests Maven
dans `Dockerfile.ci`) → `build-frontend` → **`update-gitops`** (seulement si les deux builds ont
réussi) : commit `ci: bump navigation-backend/frontend to <SHA>` dans `navigation-gitops`
(`overlays/dev`), puis ArgoCD (Application `navigation-dev`) déploie. Le secret `gitops-creds`
(jeton limité à `navigation-gitops`, écriture) est décrit dans `task-update-gitops.yaml`.
Mise en place : `infra/scripts/migration-navigation-dev.sh`.

## 1. Secrets (à créer dans la VM, jamais dans Git)

Les jetons sont saisis avec `read -s` : ils ne s'affichent pas et ne restent pas dans l'historique.

```bash
read -s -p "Jeton GitHub (lecture seule) : " GHT; echo
kubectl -n tekton-pipelines create secret generic github-creds \
  --from-literal=username=khouloudby --from-literal=password="$GHT"

read -s -p "Jeton Docker Hub (écriture) : " DHT; echo
kubectl -n tekton-pipelines create secret docker-registry dockerhub-creds \
  --docker-server=https://index.docker.io/v1/ \
  --docker-username=khouloud01 --docker-password="$DHT"

unset GHT DHT
```

## 2. Ressources Tekton

Depuis la VM, après avoir copié le dossier `infra/tekton/kubeadm` (voir la note ci-dessous) :

```bash
kubectl apply -f ~/kubeadm-tekton/serviceaccount.yaml
kubectl apply -f ~/kubeadm-tekton/workspace-pvc.yaml
kubectl apply -f ~/kubeadm-tekton/task-git-clone.yaml
kubectl apply -f ~/kubeadm-tekton/task-frontend-checks.yaml
kubectl apply -f ~/kubeadm-tekton/task-kaniko-build.yaml
kubectl apply -f ~/kubeadm-tekton/pipeline.yaml
```

## 3. Lancement manuel

Remplacer `SHA` dans `pipelinerun.yaml` par le SHA court du commit (par exemple `239f095`), puis :

```bash
kubectl create -f ~/kubeadm-tekton/pipelinerun.yaml
kubectl -n tekton-pipelines get pipelinerun -w
```

Suivi détaillé : `kubectl -n tekton-pipelines get pods` puis `kubectl -n tekton-pipelines logs <pod> --all-containers`.

## Points d'attention

- **Mémoire** : Kaniko compile le backend (`mvn verify`) dans l'image. La VM a environ 1,7 Go libres :
  risque d'éviction. Si le build est expulsé, il faudra plus de mémoire avant de relancer.
- **Durée** : la compilation Maven puis le build Kaniko prennent plusieurs minutes.
- **Cache** : désactivé dans cette version (pas de dépôt de cache sur Docker Hub).
