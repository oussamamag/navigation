# Navigation

**Plateforme Intégrée d'Assistance à la Navigation Aérienne** — a web-based **operational-support**
platform for air-navigation services (flights, AIS documentation, agents & certifications, internal
chat, statistics, and a governed AI assistant).

> ⚠️ Support tool only — **not** a certified ATC system. The AI never makes critical decisions.
> See [`docs/SPEC.md`](docs/SPEC.md) §6.2.

## Stack
Angular 18 + Angular Material · Spring Boot 3.3 (Java 21) · PostgreSQL 16 + PGVector · JWT security ·
WebSocket · Spring AI (RAG) · MinIO · Docker · Prometheus/Grafana.

## Repository layout
```
navigation-backend/   Spring Boot API (com.navigation.* layered packages)
navigation-frontend/  Angular workspace (core / shared / features)
deploy/                Kustomize base + overlays (minikube/cloud) -- ArgoCD watches this
navigation-app.yaml     ArgoCD Application (minikube) -- single-repo GitOps, see docs/DEPLOYMENT.md
docker-compose.yml      local/dev orchestration
infra/                  nginx, monitoring, tekton, argocd, scripts, .env.example
docs/                   SPEC.md, PLANNING.md, ADRs, extracted cahier des charges
.claude/                custom skills (spring-module, angular-feature, spring-ai-rag) + navigation-builder agent
```

## Prerequisites
- **JDK 21** (the backend targets Java 21). If your `JAVA_HOME` points elsewhere, override it per build:
  - PowerShell: `$env:JAVA_HOME="C:\Program Files\Java\jdk-21"`
  - bash: `export JAVA_HOME="/c/Program Files/Java/jdk-21"`
- **Node 22** + npm 10
- **PostgreSQL 16** for local dev (defaults `postgres`/`postgres`, DB `navigation`) — or use the Docker DB
- **Docker** (for the full stack and Postgres/PGVector)
- Behind a TLS-intercepting proxy, Maven may need the OS trust store:
  `MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=WINDOWS-ROOT"` (Windows).

## Run with Docker (recommended)
```bash
cp infra/.env.example infra/.env      # then edit secrets
make up                               # postgres + backend + frontend + nginx + minio
# App via nginx edge:   http://localhost:8081
# Frontend direct:      http://localhost:4200
# Backend API:          http://localhost:8085/api/v1/ping
# Swagger UI:           http://localhost:8085/swagger-ui.html
make up-observability                 # also start Prometheus (:9090) + Grafana (:3000)
```

## AI assistant — switchable LLM provider (ADR 0004)
The provider is chosen by config; the default runs **Ollama locally in Docker** (no API keys, data
stays local). Pull the models once after the stack is up:
```bash
docker compose exec ollama ollama pull qwen2.5:0.5b       # chat
docker compose exec ollama ollama pull nomic-embed-text   # embeddings (for RAG)
# check what's active:  GET http://localhost:8085/api/v1/ai/info  ->  {"provider":"ollama",...}
```
Switch providers with env (see `docs/adr/0004-ai-provider-switchable.md`):
```bash
# OpenAI:     NAVIGATION_AI_CHAT=openai   NAVIGATION_AI_EMBEDDING=openai   OPENAI_API_KEY=...
# Anthropic:  NAVIGATION_AI_CHAT=anthropic ANTHROPIC_API_KEY=...   (embedding stays ollama/openai)
```

### RAG document assistant (Phase 1G)
Uploaded documents (GED) are chunked, embedded and stored in **PGVector**; the assistant answers
**only from retrieved excerpts and cites its sources** (governance: SPEC §6.2). Open **Assistant IA**
in the app, or:
```bash
# ask (grounded, cited):   POST /api/v1/ai/ask   {"question":"…"}   (needs DOCUMENTS:READ)
# re-index everything:      POST /api/v1/ai/reindex                 (needs DOCUMENTS:UPDATE)
```
> Answer quality (clean refusal, no hallucination) depends on the model. The default
> `qwen2.5:0.5b` is a tiny demo model — switch to a larger local model or OpenAI/Anthropic for
> production-grade grounding. Retrieval uses `navigation.ai.rag.similarity-threshold` (default
> **0.75** — raised from 0.5 on 2026-11-06 after measuring unrelated questions scoring high enough
> to pass as grounded at 0.5). Switching the **embedding** provider changes vector dimensions —
> re-run `/ai/reindex`.

## Run locally (dev)
Local dev uses your **local PostgreSQL** (`postgres`/`postgres` on `localhost:5432`) — these are the
built-in defaults in `application.yml`, overridable via `NAVIGATION_DB_*` env.
```bash
# 1. Database — one-time: create the schema DB on your local Postgres
psql -h localhost -U postgres -c "CREATE DATABASE navigation;"
#   (Alternative: use the Docker DB instead ->  docker compose up -d postgres,
#    then set NAVIGATION_DB_URL/USER/PASSWORD to navigation/navigation on :5442)

# 2. Backend  (JAVA_HOME must be JDK 21 — this machine defaults to JDK 11, which the
#    Spring Boot 3.3 Maven plugin cannot run under)
cd navigation-backend
#   PowerShell:  $env:JAVA_HOME="C:\Program Files\Java\jdk-21"; mvn spring-boot:run
#   bash:        JAVA_HOME="/c/Program Files/Java/jdk-21" mvn spring-boot:run
#   or just:     ./run-dev.ps1              # sets JDK 21 then runs spring-boot:run
mvn spring-boot:run                        # http://localhost:8085

# 3. Frontend (proxies /api -> :8085 via proxy.conf.json)
cd navigation-frontend && npm start        # http://localhost:4200
```

> **pgvector note:** the AI/RAG module (Phase 1G) needs the `vector` extension. Stock local Postgres
> doesn't ship it, so the Phase-0 baseline only enables `pgcrypto`; `vector` is added by the AI
> module's own changeset. Before building Phase 1G locally, either install pgvector into your local
> Postgres or run the DB via the `pgvector/pgvector` Docker image (compose already uses it).

> **Port note:** the backend uses **8085**, not the conventional 8080, because Oracle XE
> (TNS listener / XDB HTTP) occupies 8080 on this host. Change it in
> `navigation-backend/src/main/resources/application.yml` (`server.port`) plus `docker-compose.yml`,
> `infra/nginx/nginx.conf`, `navigation-frontend/proxy.conf.json`, and `infra/monitoring/prometheus.yml`
> if you ever free up 8080.

## Build & test
```bash
make build-backend     # mvn verify  (build + unit tests)
make build-frontend    # ng build
make lint              # ng lint
```

## Phase 0 status (this scaffold)
- ✅ Backend skeleton: JWT security, `hasPermission` RBAC seam, JPA auditing base, OpenAPI, Liquibase
  baseline (pgvector + pgcrypto extensions), Actuator/Prometheus, global error handler — `mvn verify` green.
- ✅ Frontend skeleton: Material shell (sidebar + topbar per mockup), lazy routing, dashboard
  **vertical slice** calling `/api/v1/ping`, placeholder module routes — `ng build` + `ng lint` green.
- ✅ Infra: docker-compose (postgres/pgvector, backend, frontend, nginx, minio, prometheus,
  grafana), Dockerfiles, nginx edge proxy, `.env.example`, Makefile, GitHub Actions CI.
- ✅ Decisions recorded: [ADR 0001 (JWT)](docs/adr/0001-auth-jwt.md),
  [ADR 0002 (Angular Material)](docs/adr/0002-ui-angular-material.md).

**Next:** Phase 1A — real authentication (login/refresh, user store). See
[`docs/PLANNING.md`](docs/PLANNING.md) for the full roadmap and the recommended build order.

## Documentation
- [`docs/SPEC.md`](docs/SPEC.md) — functional & technical spec (modules, data model, RBAC, AI governance)
- [`docs/PLANNING.md`](docs/PLANNING.md) — phased roadmap
- [`CLAUDE.md`](CLAUDE.md) — conventions for contributors and the `navigation-builder` agent
