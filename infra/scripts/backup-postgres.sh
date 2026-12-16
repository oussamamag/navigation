#!/bin/sh
# Backs up the Navigation PostgreSQL database with pg_dump (custom format, compressed).
# Keeps the last N backups (rotation), deletes older ones.
#
# Usage (against docker-compose, from repo root):
#   docker compose -f infra/docker-compose.yml exec -T postgres sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -F c' > backup.dump
# Or run this script directly where pg_dump/psql are on PATH, pointing at any reachable Postgres
# (docker-compose on localhost:5442, or a kubectl port-forward of the "postgres" Service).
#
# Env vars (all have defaults matching the project's dev config):
#   PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE, BACKUP_DIR, KEEP

set -eu

PGHOST="${PGHOST:-localhost}"
PGPORT="${PGPORT:-5442}"
PGUSER="${PGUSER:-navigation}"
PGPASSWORD="${PGPASSWORD:-navigation}"
PGDATABASE="${PGDATABASE:-navigation}"
BACKUP_DIR="${BACKUP_DIR:-$(dirname "$0")/../backups}"
KEEP="${KEEP:-7}"

export PGPASSWORD

mkdir -p "$BACKUP_DIR"
timestamp=$(date -u +"%Y%m%dT%H%M%SZ")
outfile="$BACKUP_DIR/navigation-${timestamp}.dump"

echo "[backup] Dumping ${PGDATABASE}@${PGHOST}:${PGPORT} -> ${outfile}"
pg_dump -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -F c -f "$outfile"

size=$(du -h "$outfile" | cut -f1)
echo "[backup] Done (${size})."

# Rotation: keep only the $KEEP most recent backups
count=$(ls -1 "$BACKUP_DIR"/navigation-*.dump 2>/dev/null | wc -l)
if [ "$count" -gt "$KEEP" ]; then
  to_delete=$((count - KEEP))
  echo "[backup] Rotating: removing $to_delete old backup(s), keeping the $KEEP most recent."
  ls -1t "$BACKUP_DIR"/navigation-*.dump | tail -n "$to_delete" | xargs rm -f
fi
