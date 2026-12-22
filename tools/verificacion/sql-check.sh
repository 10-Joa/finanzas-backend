#!/usr/bin/env bash
# Valida el SQL de los repositorios contra un PostgreSQL REAL cargado con db/finanzas-schema.sql (sin Docker ni Testcontainers).
# Extrae las sentencias directamente del código Java y las ejecuta con binding tipado (PREPARE/EXECUTE), como hace R2DBC.
# Requisitos (Ubuntu): sudo apt-get install -y postgresql python3-pip && pip install --break-system-packages psycopg2-binary
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$HERE/../.." && pwd)
if ! pg_lsclusters 2>/dev/null | grep -q online; then sudo pg_ctlcluster "$(pg_lsclusters -h | awk '{print $1}')" main start; sleep 3; fi
PSQL="psql -h localhost -U claude -d finanzas"
export PGPASSWORD=x
if ! $PSQL -c '\dt' >/dev/null 2>&1; then
  su postgres -c "psql -c \"CREATE ROLE claude SUPERUSER LOGIN PASSWORD 'x'\" -c 'CREATE DATABASE finanzas OWNER claude'" || true
  $PSQL -v ON_ERROR_STOP=1 -q -f "$REPO/db/finanzas-schema.sql"
fi
REPO="$REPO" python3 "$HERE/sqlcheck_paso4.py"
