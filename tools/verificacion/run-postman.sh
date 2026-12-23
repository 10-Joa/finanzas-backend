#!/usr/bin/env bash
# Ejecuta las colecciones de Postman contra el API real y un PostgreSQL TEMPORAL (no toca la base de desarrollo).
# Uso:  bash tools/verificacion/run-postman.sh 5        (una o varias: 3 4 5)
# Requisitos: Docker, JDK 25 y Node (newman se descarga con npx). Usa los puertos 55432 y 18080 (PG_PORT y API_PORT los cambian).
set -euo pipefail
cd "$(dirname "$0")/../.."
[ $# -gt 0 ] || { echo "Indica el número de paso, por ejemplo: $0 5"; exit 1; }
PG_PORT=${PG_PORT:-55432}; API_PORT=${API_PORT:-18080}; NAME=finanzas-verificacion-$$; TMP=$(mktemp -d); API_PID=
cleanup() { [ -z "$API_PID" ] || { kill "$API_PID" 2>/dev/null || true; wait "$API_PID" 2>/dev/null || true; }; docker rm -f -v "$NAME" >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

./gradlew bootJar --console=plain -q
docker run -d --name "$NAME" -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p "$PG_PORT:5432" postgres:17 >/dev/null
# Por TCP: durante la inicialización de la imagen el servidor solo escucha en el socket local
for _ in $(seq 60); do docker exec "$NAME" pg_isready -q -h 127.0.0.1 -U finanzas && break; sleep 0.5; done
docker exec -i "$NAME" psql -q -U finanzas -d finanzas -v ON_ERROR_STOP=1 < db/finanzas-schema.sql >/dev/null

DB_PORT=$PG_PORT SERVER_PORT=$API_PORT JWT_PRIVATE_KEY_LOCATION="$TMP/private.pem" JWT_PUBLIC_KEY_LOCATION="$TMP/public.pem" \
  java -jar build/libs/finanzas-api-*.jar > "$TMP/api.log" 2>&1 &
API_PID=$!
for _ in $(seq 120); do curl -fsS "http://localhost:$API_PORT/actuator/health" >/dev/null 2>&1 && break; kill -0 "$API_PID" 2>/dev/null || break; sleep 0.5; done
curl -fsS "http://localhost:$API_PORT/actuator/health" >/dev/null || { tail -40 "$TMP/api.log"; exit 1; }

RESULT=0
for paso in "$@"; do
  npx --yes newman@6 run "postman/finanzas-paso$paso.postman_collection.json" \
    --env-var "baseUrl=http://localhost:$API_PORT/api/v1" --reporters cli --reporter-cli-no-success-assertions --reporter-cli-no-banner --reporter-cli-no-console || RESULT=1
done
if grep -q ' ERROR ' "$TMP/api.log"; then echo "--- Errores en el log del API"; grep ' ERROR ' "$TMP/api.log" | head; RESULT=1; fi
exit $RESULT
