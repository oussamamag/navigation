#!/usr/bin/env bash
# Garde-fou avant tout déploiement cloud (voir deploy/overlays/cloud/README.md).
# Échoue si :
#   - le rendu Kustomize de l'overlay cloud ne se construit pas ;
#   - il reste des placeholders REPLACE_ME_* ;
#   - un mot de passe de développement apparaît dans le dépôt.
set -euo pipefail

cd "$(dirname "$0")/../.."
OVERLAY=deploy/overlays/cloud
status=0

rendered="$(kubectl kustomize "$OVERLAY")" || { echo "ECHEC : le rendu Kustomize de $OVERLAY a échoué"; exit 1; }

if grep -q "REPLACE_ME" <<<"$rendered"; then
  echo "ECHEC : placeholders REPLACE_ME_* restants dans le rendu de $OVERLAY :"
  grep -n "REPLACE_ME" <<<"$rendered"
  status=1
fi

if git grep -n -e "navigation-minio-secret" -e "dev-only-change-me" -- deploy infra ':!*secret-removal.yaml' ':!*secret.yaml' ':!*check-cloud-overlay.sh' ':!infra/.env.example' >/dev/null 2>&1; then
  echo "ECHEC : mot de passe de développement trouvé dans le dépôt :"
  git grep -n -e "navigation-minio-secret" -e "dev-only-change-me" -- deploy infra ':!*secret-removal.yaml' ':!*secret.yaml' ':!*check-cloud-overlay.sh' ':!infra/.env.example'
  status=1
fi

if [ "$status" -eq 0 ]; then
  echo "OK : overlay cloud prêt pour la vérification."
fi
exit "$status"
