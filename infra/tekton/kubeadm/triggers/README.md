# Webhook GitHub → Tekton sur le cluster kubeadm

Chaque `git push` sur `master` lance une PipelineRun qui construit et publie les images au SHA du commit.
Le fichier `event-listener.yaml` reçoit le webhook, vérifie sa signature HMAC, puis crée la PipelineRun.

Un webhook GitHub ne peut pas atteindre `192.168.174.128` (adresse privée) : il faut un tunnel public
vers le service de l'EventListener.

## 1. Installer Tekton Triggers (sur le nœud de contrôle)

```bash
kubectl apply -f https://storage.googleapis.com/tekton-releases/triggers/previous/v0.30.0/release.yaml
kubectl apply -f https://storage.googleapis.com/tekton-releases/triggers/previous/v0.30.0/interceptors.yaml
kubectl -n tekton-pipelines get pods -l app.kubernetes.io/part-of=tekton-triggers -w
```

Attendre que les pods `tekton-triggers-controller`, `tekton-triggers-webhook` et `tekton-triggers-core-interceptors` soient `Running 1/1`.
La version v0.30.0 est un choix à vérifier : si les pods ne démarrent pas, consulter la matrice de compatibilité de Tekton avant de changer.

## 2. Créer le secret HMAC (une seule fois, jamais dans Git)

Générer une valeur aléatoire, puis la saisir sans l'afficher :

```bash
read -s -p "Secret du webhook (même valeur dans GitHub) : " WHS; echo
kubectl -n tekton-pipelines create secret generic github-webhook-secret --from-literal=secretToken="$WHS"
unset WHS
```

## 3. Déployer les ressources Triggers

Depuis le dossier copié sur la VM (`~/kubeadm-tekton/triggers`) :

```bash
kubectl apply -f ~/kubeadm-tekton/triggers/trigger-rbac.yaml
kubectl apply -f ~/kubeadm-tekton/triggers/trigger-binding.yaml
kubectl apply -f ~/kubeadm-tekton/triggers/trigger-template.yaml
kubectl apply -f ~/kubeadm-tekton/triggers/event-listener.yaml
kubectl -n tekton-pipelines get eventlisteners,pods | grep -i listener
```

Le service créé s'appelle `el-navigation-github-listener`, sur le port 8080.

## 4. Exposer le service pour GitHub

Sur le nœud de contrôle, laisser ce terminal ouvert :

```bash
kubectl -n tekton-pipelines port-forward svc/el-navigation-github-listener 8080:8080 --address 0.0.0.0
```

Sur Windows (PowerShell), créer un tunnel public temporaire vers ce port (cloudflared doit être installé) :

```bash
cloudflared tunnel --url http://192.168.174.128:8080
```

Noter l'adresse `https://xxxx.trycloudflare.com` affichée. Elle change à chaque lancement de la commande.

## 5. Déclarer le webhook dans GitHub

Dans le dépôt : *Settings → Webhooks → Add webhook* :
- **Payload URL** : `https://xxxx.trycloudflare.com` (l'adresse du tunnel)
- **Content type** : `application/json`
- **Secret** : la même valeur que dans l'étape 2
- **Events** : *Just the push event*

## 6. Tester

Faire un petit commit (par exemple un commentaire dans `README.md`) et le pousser sur `master`. Puis :

```bash
kubectl -n tekton-pipelines get pipelinerun -w
```

Une nouvelle PipelineRun `navigation-build-trigger-...` doit apparaître, avec le SHA du commit poussé.
Dans la page du webhook sur GitHub, la livraison doit afficher un code `200`.

## Limites à présenter

- Le tunnel `trycloudflare` est temporaire : une nouvelle adresse à chaque lancement, à reporter dans GitHub.
  Pour une adresse stable, il faut un domaine et un tunnel nommé.
- Le port-forward et le tunnel doivent rester actifs pendant la démonstration.
- La signature HMAC est vérifiée avant tout lancement : une requête sans signature valide ne crée aucune PipelineRun.
