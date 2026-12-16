# Minikube overlay

Local deployment on the minikube cluster, using the dev-default secrets already in `base/secret.yaml`.

## One-time setup

```bash
minikube addons enable ingress

# Build the images the same way docker-compose does, then load them into minikube's own
# containerd (minikube does NOT see images built by the host's Docker Desktop otherwise):
cd navigation-backend && mvn -q -DskipTests package && cd ..
docker build -t navigation-backend:latest ./navigation-backend
docker build -t navigation-frontend:latest ./navigation-frontend
minikube image load navigation-backend:latest
minikube image load navigation-frontend:latest
```

## Deploy

```bash
kubectl apply -k deploy/overlays/minikube
kubectl -n navigation-dev get pods -w
```

## Reach the app

The Ingress host defaults to `navigation.local` (base/ingress.yaml). Point it at minikube's
address, then browse to it:

```bash
# Run in its own terminal, keep it open -- routes the Ingress to localhost:
minikube tunnel

# One-time: map the hostname
echo "127.0.0.1 navigation.local" >> /c/Windows/System32/drivers/etc/hosts   # run as Administrator
```

Then open http://navigation.local.

## After the first deploy

Pull the Ollama models once the `ollama` pod is Running (AI assistant won't answer without them,
same as the docker-compose "ai" profile):

```bash
kubectl exec -n navigation-dev deploy/ollama -- ollama pull qwen2.5:0.5b
kubectl exec -n navigation-dev deploy/ollama -- ollama pull nomic-embed-text
```

## Redeploying after a code change

Rebuild, reload, and restart the rollout (`kubectl apply` alone won't pick up a same-tag image
change):

```bash
docker build -t navigation-backend:latest ./navigation-backend
minikube image load navigation-backend:latest
kubectl -n navigation-dev rollout restart deployment/backend
```
