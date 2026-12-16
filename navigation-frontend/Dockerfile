# --- Build stage ---
FROM node:22-alpine AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

# --- Runtime stage (static via nginx) ---
# nginxinc/nginx-unprivileged runs the master process as a non-root user out of the box (least
# privilege vs. plain nginx:alpine, which runs as root) — it listens on 8080 by default, hence
# nginx.conf's `listen 8080;` and the EXPOSE below; every other place that assumed port 80 for this
# container (infra/nginx/nginx.conf's proxy_pass, infra/k8s/base/frontend.yaml, docker-compose's
# port mapping) was updated to match.
FROM nginxinc/nginx-unprivileged:alpine
# Correctifs de sécurité des paquets Alpine de l'image de base (le scan Trivy du pipeline bloque
# toute faille CRITIQUE corrigeable, ex. CVE-2026-111497 dans brotli-libs). Root le temps de
# l'installation seulement, puis retour à l'utilisateur non privilégié de l'image (101).
USER root
RUN apk upgrade --no-cache
USER 101
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 8080
