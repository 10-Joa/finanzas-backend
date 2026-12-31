#!/usr/bin/env bash
# Ejecuta las colecciones de Postman contra el API real con PostgreSQL y Mailpit TEMPORALES (no toca la base de desarrollo).
# Uso:  bash postman/run-postman.sh 10       (una o varias: 1 2 3 4 5 6 7 8 9a 9b 10 11 12 13 14 17 18 19 20 21 22; la 16 va sola)
# Requisitos: Docker, JDK 25 y Node (newman se descarga con npx). Puertos: 55432, 18080, 11025 y 18025
# (PG_PORT, API_PORT, SMTP_PORT y MAIL_UI_PORT los cambian, por ejemplo para ejecutar varias a la vez).
set -euo pipefail
cd "$(dirname "$0")/.."
[ $# -gt 0 ] || { echo "Indica el número de paso, por ejemplo: $0 6"; exit 1; }
# Solo la 16 prueba la confirmación del correo: en las demás, las cuentas nacen confirmadas
case " $* " in " 16 ") EMAIL_VERIFICATION=true ;; *" 16 "*) echo "La colección 16 se ejecuta sola: $0 16"; exit 1 ;; *) EMAIL_VERIFICATION=false ;; esac
PG_PORT=${PG_PORT:-55432}; API_PORT=${API_PORT:-18080}; SMTP_PORT=${SMTP_PORT:-11025}; MAIL_UI_PORT=${MAIL_UI_PORT:-18025}
NAME=finanzas-verificacion-$$; TMP=$(mktemp -d); API_PID=
cleanup() { [ -z "$API_PID" ] || { kill "$API_PID" 2>/dev/null || true; wait "$API_PID" 2>/dev/null || true; }; docker rm -f -v "$NAME" "$NAME-mail" >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

[ -n "${SKIP_BUILD:-}" ] || ./gradlew bootJar --console=plain -q
docker run -d --name "$NAME-mail" -p "$SMTP_PORT:1025" -p "$MAIL_UI_PORT:8025" axllent/mailpit >/dev/null
docker run -d --name "$NAME" -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p "$PG_PORT:5432" postgres:17 >/dev/null
# Por TCP: durante la inicialización de la imagen el servidor solo escucha en el socket local
for _ in $(seq 60); do docker exec "$NAME" pg_isready -q -h 127.0.0.1 -U finanzas && break; sleep 0.5; done

# Flyway crea las tablas al arrancar. El límite por IP sube: aquí todas las colecciones salen de la misma dirección.
# El job de recurrentes corre cada 2 s para no esperar un minuto en la colección del paso 6
# LOCAL_ENV_FILE: no lee tu .env, así que nunca envía correos de verdad
LOCAL_ENV_FILE=ninguno EMAIL_VERIFICATION=$EMAIL_VERIFICATION MAIL_HOST=localhost DB_PORT=$PG_PORT SERVER_PORT=$API_PORT MAIL_ENABLED=true MAIL_PORT=$SMTP_PORT RECURRING_JOB_INTERVAL=${RECURRING_JOB_INTERVAL:-2s} RECURRING_JOB_INITIAL_DELAY=1s \
  RATE_LIMIT_MAX_REQUESTS=${RATE_LIMIT_MAX_REQUESTS:-1000} RATE_LIMIT_MAX_REGISTRATIONS=1000 DAILY_EMAILS=1000 \
  JWT_PRIVATE_KEY_LOCATION="$TMP/private.pem" JWT_PUBLIC_KEY_LOCATION="$TMP/public.pem" \
  java -jar build/libs/finanzas-api-*.jar > "$TMP/api.log" 2>&1 &
API_PID=$!
for _ in $(seq 120); do curl -fsS "http://localhost:$API_PORT/actuator/health/readiness" >/dev/null 2>&1 && break; kill -0 "$API_PID" 2>/dev/null || break; sleep 0.5; done
curl -fsS "http://localhost:$API_PORT/actuator/health/readiness" >/dev/null || { tail -40 "$TMP/api.log"; exit 1; }

RESULT=0
for paso in "$@"; do
  npx --yes newman@6 run "postman/finanzas-paso$paso.postman_collection.json" \
    --env-var "baseUrl=http://localhost:$API_PORT/api/v1" --env-var "serverUrl=http://localhost:$API_PORT" \
    --env-var "mailUrl=http://localhost:$MAIL_UI_PORT" --env-var "myEmail=correo$$@example.com" --reporters cli --reporter-cli-no-success-assertions --reporter-cli-no-banner --reporter-cli-no-console || RESULT=1
done
if grep -q ' ERROR ' "$TMP/api.log"; then echo "--- Errores en el log del API"; grep ' ERROR ' "$TMP/api.log" | head; RESULT=1; fi
exit $RESULT
