#!/usr/bin/env bash
# Copia de toda la base en un archivo, con pg_dump. Solo necesita Docker. Uso y ejemplos: db/README.md
#   PGHOST PGPORT PGDATABASE PGUSER PGPASSWORD PGSSLMODE   la conexión, con el usuario dueño de las tablas
#   RESPALDO_DIR      dónde guardar (backups, que no se sube al repositorio)
#   RESPALDO_GUARDAR  cuántas copias conservar (14)
#   RESPALDO_RED      red de Docker, si la base está en otro contenedor
set -euo pipefail
cd "$(dirname "$0")/.."
: "${PGHOST:?Falta PGHOST}" "${PGDATABASE:?Falta PGDATABASE}" "${PGUSER:?Falta PGUSER}" "${PGPASSWORD:?Falta PGPASSWORD}"
export PGHOST PGDATABASE PGUSER PGPASSWORD PGPORT="${PGPORT:-5432}" PGSSLMODE="${PGSSLMODE:-verify-full}"
[ "$PGSSLMODE" != verify-full ] || export PGSSLROOTCERT=system
DIR=${RESPALDO_DIR:-backups}; KEEP=${RESPALDO_GUARDAR:-14}
[[ $KEEP =~ ^[1-9][0-9]*$ ]] || { echo "RESPALDO_GUARDAR debe ser un número mayor que cero"; exit 1; }
postgres() { docker run --rm -i ${RESPALDO_RED:+--network "$RESPALDO_RED"} -e PGHOST -e PGPORT -e PGDATABASE -e PGUSER -e PGPASSWORD -e PGSSLMODE ${PGSSLROOTCERT:+-e PGSSLROOTCERT} postgres:17-alpine@sha256:84962f84a57fd2e6333de040999ad81cb6497e10bbf428579955fec06c5db325 "$@"; }

umask 077   # tiene los datos de todos: solo la lee quien la crea
mkdir -p "$DIR"
FILE="$DIR/finanzas-$(date +%Y%m%d-%H%M%S).dump"
trap 'rm -f "$FILE.parcial"' EXIT
postgres pg_dump --format=custom --no-owner --no-acl > "$FILE.parcial"
# Una copia que no se puede leer no cuenta, y no debe desplazar a una buena. Sin grep -q: corta la lectura y daría por mala una buena
postgres pg_restore --list < "$FILE.parcial" | grep "TABLE DATA public users" > /dev/null || { echo "La copia no es válida: se descarta"; exit 1; }
mv "$FILE.parcial" "$FILE"
echo "Copia guardada: $FILE ($(du -h "$FILE" | cut -f1))"
ls -1 "$DIR"/finanzas-*.dump | sort -r | tail -n +$((KEEP + 1)) | while read -r old; do rm -f "$old"; echo "Copia antigua borrada: $old"; done
