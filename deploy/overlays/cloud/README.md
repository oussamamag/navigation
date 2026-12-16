# Cloud overlay

Starting point for a real deployment. Not applied anywhere automatically — treat every
`REPLACE_ME_*` as a required edit, and read through the checklist below before the first apply.

## Before applying

1. **Images** — `kustomization.yaml`'s `images:` block already points at the real images used for
   the Azure deployment (`khouloud01/navigation-backend`/`navigation-frontend` on Docker Hub,
   `:latest`). Tighten `newTag` to a real tag (git SHA/semver) once the Tekton pipeline's
   image-tag-update loop exists (see "Open gaps" in `docs/DEPLOYMENT.md`) — until then `:latest`
   is honest, not a placeholder.
2. **Ingress host + TLS** — `ingress.yaml`: real domain, and a real `cert-manager.io/cluster-issuer`
   (or drop the TLS block / annotation if you're fronting this with a different TLS terminator).
3. **Secrets** — `secret-removal.yaml` strips the dev-default `backend-secret` / `postgres-secret`
   / `minio-secret` from this overlay's output on purpose. Supply the real ones separately,
   applied straight to the cluster (never committed) — e.g.:
   ```bash
   kubectl -n navigation create secret generic backend-secret \
     --from-literal=NAVIGATION_DB_PASSWORD='...' \
     --from-literal=NAVIGATION_JWT_SECRET='...' \
     --from-literal=NAVIGATION_TOTP_ENCRYPTION_KEY='...' \
     --from-literal=OPENAI_API_KEY='...' \
     --from-literal=ANTHROPIC_API_KEY='...' \
     --from-literal=NAVIGATION_MINIO_ACCESS_KEY='...' \
     --from-literal=NAVIGATION_MINIO_SECRET_KEY='...'
   kubectl -n navigation create secret generic postgres-secret \
     --from-literal=POSTGRES_PASSWORD='...'
   kubectl -n navigation create secret generic minio-secret \
     --from-literal=MINIO_ROOT_USER='...' \
     --from-literal=MINIO_ROOT_PASSWORD='...'
   ```
   `NAVIGATION_MINIO_ACCESS_KEY`/`SECRET_KEY` on `backend-secret` must match `MINIO_ROOT_USER`/
   `MINIO_ROOT_PASSWORD` on `minio-secret` — same keep-in-sync pattern as the Postgres password.
   For a GitOps setup (ArgoCD), use Sealed Secrets or External Secrets Operator instead, so the
   *encrypted* form can live in Git — plain `kubectl create secret` is a manual-apply stopgap.
4. **Database** — base ships an in-cluster Postgres (`postgres.yaml`) for parity with dev. For
   real production, point `NAVIGATION_DB_URL` (configmap.yaml, patched here if needed) at a managed
   database (RDS/Cloud SQL/...) instead, and drop `postgres.yaml` from this overlay (a
   `$patch: delete`, same pattern as `secret-removal.yaml`) once you do.
5. **AI provider** — base defaults to the in-cluster Ollama (`ollama.yaml`), same as dev. For
   production-grade answer quality, switch `NAVIGATION_AI_CHAT`/`NAVIGATION_AI_EMBEDDING`
   (configmap.yaml) to `openai`/`anthropic` and supply the matching API key secret instead of
   running Ollama in-cluster — see ADR 0004.
6. **Backend replica count** — raised to 2 (was stuck at 1 while storage was a `ReadWriteOnce`
   filesystem PVC). `storage.yaml` + `minio.yaml` switch this overlay to the MinIO-backed
   `DocumentStorage` (ADR 0003's planned swap, implemented and tested 2026-11-03), so uploads are
   no longer tied to one pod's disk.
7. **Uptime SLA and retention** (SPEC §10 Q6) are still open. Concurrent-user capacity is not —
   see `docs/DEPLOYMENT.md` §7ter (measured with k6, found and fixed a real HikariCP bottleneck).

## Apply

```bash
kubectl apply -k deploy/overlays/cloud
```
