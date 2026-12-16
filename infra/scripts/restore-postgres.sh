#!/bin/sh
# Restores a Navigation PostgreSQL backup produced by backup-postgres.sh.
# Drops and recreates the target database's objects (pg_restore --clean --if-exists),
# so it can be re-run safely against a non-empty database.
#
# Usage: ./restore-postgres.sh <path-to-dump-file>
#
# Env vars (same defaults as backup-postgres.sh):
#   PGHOST, PGPORT, PGUSER, PGPASSWORD, PGDATABASE

set -eu

if [ $# -lt 1 ]; then
  echo "Usage: $0 <path-to-dump-file>" >&2
  exit 1
fi

dumpfile="$1"
if [ ! -f "$dumpfile" ]; then
  echo "[restore] File not found: $dumpfile" >&2
  exit 1
fi

PGHOST="${PGHOST:-localhost}"
PGPORT="${PGPORT:-5442}"
PGUSER="${PGUSER:-navigation}"
PGPASSWORD="${PGPASSWORD:-navigation}"
PGDATABASE="${PGDATABASE:-navigation}"

export PGPASSWORD

echo "[restore] Restoring ${dumpfile} -> ${PGDATABASE}@${PGHOST}:${PGPORT}"
pg_restore -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" --clean --if-exists --no-owner "$dumpfile"
echo "[restore] Done."
