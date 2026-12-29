#!/usr/bin/env bash
# Carga una copia de respaldo.sh en una base VACÍA: nunca sobrescribe otra. Usa las mismas variables que respaldo.sh.
# Uso:  bash db/restaurar.sh backups/finanzas-AAAAMMDD-HHMMSS.dump        Después, vuelve a ejecutar db/usuarios.sql
set -euo pipefail
FILE=${1:?Indica el archivo de la copia}
[ -f "$FILE" ] || { echo "No existe $FILE"; exit 1; }
: "${PGHOST:?Falta PGHOST}" "${PGDATABASE:?Falta PGDATABASE}" "${PGUSER:?Falta PGUSER}" "${PGPASSWORD:?Falta PGPASSWORD}"
export PGHOST PGDATABASE PGUSER PGPASSWORD PGPORT="${PGPORT:-5432}" PGSSLMODE="${PGSSLMODE:-verify-full}"
[ "$PGSSLMODE" != verify-full ] || export PGSSLROOTCERT=system
postgres() { docker run --rm -i ${RESPALDO_RED:+--network "$RESPALDO_RED"} -e PGHOST -e PGPORT -e PGDATABASE -e PGUSER -e PGPASSWORD -e PGSSLMODE ${PGSSLROOTCERT:+-e PGSSLROOTCERT} postgres:17-alpine@sha256:84962f84a57fd2e6333de040999ad81cb6497e10bbf428579955fec06c5db325 "$@"; }

TABLES=$(postgres psql -tAc "SELECT count(*) FROM pg_tables WHERE schemaname = 'public'" < /dev/null | tr -d '\r')
[ "$TABLES" = 0 ] || { echo "La base $PGDATABASE no está vacía ($TABLES tablas): no se toca. Crea otra y restaura ahí"; exit 1; }
# Todo o nada
postgres pg_restore --no-owner --no-acl --single-transaction --exit-on-error --dbname "$PGDATABASE" < "$FILE"
echo "Copia restaurada en $PGDATABASE. Ejecuta ahora db/usuarios.sql y arranca el API"
