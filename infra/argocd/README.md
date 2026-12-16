# ArgoCD Applications

Two `Application` resources — one per Kustomize overlay. As of 2026-11-06 (second pass) this
project moved **back to a single repo**: both now point at this same `github.com/khouloudby/
Navigation` repo's `deploy/` folder, not a separate GitOps repo. (An earlier pass of this project
did build a separate `navigation-gitops` repo per the cahier des charges' "dépôt GitOps distinct"
requirement, and proved the sync/rollback mechanism live against it — see "Previously verified
live" below. The decision was then reversed in favor of one repo; see `docs/DEPLOYMENT.md`'s
Architecture section for why, including the webhook self-trigger loop that decision creates and
how `event-listener.yaml`'s CEL filter avoids it.) The minikube Application now lives at the repo
root as `navigation-app.yaml` rather than here, so it's one of the first things visible when
browsing the repo; `application-cloud.yaml` stays in this folder. Neither Application is applied
automatically; see `docs/DEPLOYMENT.md` for the full walkthrough. Quick reference:

## 1. Register the repo (one-time)

ArgoCD needs its own credential for `github.com/khouloudby/Navigation` — it reads from Git
directly, independent of Tekton's `github-creds` Secret (`infra/tekton/`). Read-only is enough:
ArgoCD only ever syncs *from* Git here, it never pushes back (that's `update-gitops`'s job, using
the separate `github-creds` Secret). Never commit the token.

```bash
kubectl apply -f - <<'EOF'
apiVersion: v1
kind: Secret
metadata:
  name: navigation-repo
  namespace: argocd
  labels:
    argocd.argoproj.io/secret-type: repository
stringData:
  type: git
  url: https://github.com/khouloudby/Navigation.git
  username: khouloudby
  password: REPLACE_WITH_A_GITHUB_PAT   # Contents: Read-only is enough for ArgoCD's own credential
EOF
```

## 2. Push the manifests

ArgoCD reads from Git, not your local working tree — commit and push `deploy/` and
`navigation-app.yaml` before applying either Application below, or it'll show
`Unknown`/`ComparisonError` until it can actually fetch the path.

## Verified live (2026-11-07, local minikube cluster, single-repo setup — current)

This is the real re-run against `khouloudby/Navigation` itself, not the abandoned separate repo.
Started by discovering the live `navigation-minikube` Application's `spec.source.repoURL` was
**still** `navigation-gitops`/`main` — the repo-consolidation `navigation-app.yaml` had been
edited in this repo but never actually `kubectl apply`'d against this cluster. Fixed and verified
end to end:

- **Repo retarget (one-time, manual by necessity — this is bootstrapping, not an ongoing sync
  cycle):** `kubectl apply -f navigation-app.yaml`. A credential for `khouloudby/Navigation`
  (Secret `navigation-repo`, argocd namespace) was already registered from an earlier pass.
- **Full redeploy of everything built this session:** the live backend was still on migration
  0018 — none of 0019 through 0033 (login lockout, Agents completion, exports, Administration
  module, MFA/sessions, document archival, apron coordination, AI features, audit before/after
  history, Excel import/webhooks) had ever reached this cluster. Rebuilt both images from commit
  `456bb52`, tagged with that real SHA (not `:latest`), loaded via `minikube image load`
  (Tekton Triggers still isn't installed here, so this used the documented no-Tekton fallback, not
  the pipeline). Bumped `deploy/overlays/minikube/kustomization.yaml`'s `newTag` to `456bb52`,
  pushed — Argo CD detected and synced it with **no manual `kubectl apply` of the actual
  resources**, `status.sync.revision` landed on that exact commit.
- **Found and fixed two real bugs this surfaced, not staged:**
  1. The new backend crash-looped for real (`CrashLoopBackOff`, 11 restarts) —
     `NAVIGATION_TOTP_ENCRYPTION_KEY est absent`. `deploy/base/secret.yaml` had never been updated
     when MFA landed; `SecretsGuard` correctly refused to start. Fixed in commit `69e246a`
     (same dev-placeholder convention as the JWT secret), pushed, Argo CD auto-synced the Secret
     change — but **a Secret value change doesn't restart pods on its own**; `kubectl rollout
     restart deployment/backend` was still needed by hand (Kubernetes doesn't watch Secret
     content for Deployments without something like Reloader installed — not installed here).
     After the restart: `{"status":"UP"}` confirmed via a real `curl` against the pod.
  2. The frontend's known crash-loop (stale cached image predating the nginx-unprivileged/8080
     change) is **resolved** by this same redeploy — confirmed `curl` → `HTTP 200` against the new
     frontend pod, no restarts.
- **Rollback, the actual GitOps-cycle part — zero manual `kubectl` anywhere in this one:** pushed
  commit `a8fed1c` scaling `backend` to 2 replicas → Argo CD auto-synced
  (`kubectl get deploy backend` → `2`, `status.sync.revision` == `a8fed1c`) → `git revert`
  (`84b4c5f`), pushed → Argo CD auto-synced the revert (`replicas` back to `1`,
  `status.sync.revision` == `84b4c5f`). This part — the actual "push a change, it lands;
  revert it, it un-lands" loop — never needed `kubectl` at all.
- `health.status` stays `Progressing` even when fully synced and genuinely healthy underneath —
  confirmed still the same pre-existing, unrelated cause: `kubectl get svc -n ingress-nginx` →
  no resources, so `Ingress/navigation-dev` never gets a `status.loadBalancer` address and Argo
  CD's built-in Ingress health check waits on that forever. Not a GitOps defect.
- The old `navigation` namespace and the unused `navigation-gitops` GitHub repo /
  `navigation-gitops-repo` Secret remain orphaned from the earlier separate-repo pass — still not
  deleted, still safe to clean up by hand whenever wanted.

**Honest summary of the "no manual kubectl" claim:** true for the ongoing GitOps cycle itself
(push → sync → revert → sync, demonstrated with real commits above). Not true for: the one-time
Application repo-retarget (bootstrapping, inherent to pointing GitOps at a new source at all), and
a Secret *content* change specifically needing a manual rollout restart (a real, separate
Kubernetes behavior, not a gap in this GitOps setup — Reloader or similar would close it, not
installed here, noted as a legitimate follow-up).

## 3. Apply

```bash
kubectl apply -f navigation-app.yaml                    # minikube overlay, auto-sync + self-heal
kubectl apply -f infra/argocd/application-cloud.yaml     # manual sync (REPLACE_ME placeholders first)
```

## 4. Watch

```bash
kubectl get application -n argocd
# or the UI: kubectl port-forward svc/argocd-server -n argocd 8080:443  ->  https://localhost:8080
```
