#!/usr/bin/env bash
# Maneja el piloto desde Git Bash. Explicación en piloto/README.md
#   bash piloto/piloto.sh             lo levanta (la primera vez, también lo prepara)
#   bash piloto/piloto.sh actualizar  guarda una copia y pasa al piloto el código que hay ahora en las dos carpetas
#   bash piloto/piloto.sh detener     lo apaga. Los datos se quedan
#   bash piloto/piloto.sh copia       guarda una copia de la base en backups/piloto
#   bash piloto/piloto.sh correo      vuelve a tomar los datos del correo del .env del backend
#   bash piloto/piloto.sh estado      qué está encendido
#   bash piloto/piloto.sh registro    lo que va diciendo el API (Ctrl+C para salir)
set -euo pipefail
cd "$(dirname "$0")"
umask 077
ENV=.env
PROJECT=${COMPOSE_PROJECT_NAME:-finanzas-piloto}
compose() { docker compose -p "$PROJECT" "$@"; }
value() { sed -n "s/^$1=//p" "$ENV" | tail -1 | sed "s/^'//; s/'\$//"; }

mail_settings() { # imprime las líneas del correo; nunca se muestran en pantalla
  local source=../.env name line
  if [ -f "$source" ] && grep -qE '^(MAIL_PASSWORD|MAIL_API_KEY)=[^[:space:]]' "$source"; then
    for name in MAIL_PROVIDER MAIL_HOST MAIL_PORT MAIL_USER MAIL_PASSWORD MAIL_AUTH MAIL_STARTTLS MAIL_API_KEY MAIL_FROM; do
      line=$(tr -d '\r' < "$source" | sed -n "s/^$name=//p" | tail -1 | sed 's/^[[:space:]]*//; s/[[:space:]]*$//')
      [ -z "$line" ] || printf "%s='%s'\n" "$name" "$line"
    done
  else
    printf '%s\n' COMPOSE_PROFILES=mailpit MAIL_HOST=mailpit MAIL_PORT=1025 MAIL_AUTH=false MAIL_STARTTLS=false "MAIL_FROM='Finanzas <piloto@finanzas.local>'"
  fi
}
write_env() { # conserva las contraseñas y los puertos, y pone el correo de ahora
  { [ ! -f "$ENV" ] || grep -vE '^(MAIL_|COMPOSE_PROFILES)' "$ENV"; mail_settings; } > "$ENV.nuevo"
  mv "$ENV.nuevo" "$ENV"
}
prepare() {
  if [ ! -f "$ENV" ]; then
    # Con otra contraseña, la base que ya existe no se podría abrir
    if docker volume inspect "${PROJECT}_datos" > /dev/null 2>&1; then
      echo "Ya hay datos del piloto, pero falta piloto/.env con sus contraseñas. No se toca nada: mira piloto/README.md"; exit 1
    fi
    printf 'DB_MIGRATION_PASSWORD=%s\nDB_PASSWORD=%s\n' "$(openssl rand -hex 24)" "$(openssl rand -hex 24)" > "$ENV"
    write_env
  fi
  if [ ! -f secretos/public.pem ]; then
    mkdir -p secretos
    openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out secretos/private.pem 2> /dev/null
    openssl pkey -in secretos/private.pem -pubout -out secretos/public.pem
    chmod 755 secretos; chmod 644 secretos/*.pem # el API corre con otro usuario dentro del contenedor
  fi
}
start() {
  compose up -d --wait web "$@" || { echo; echo "No arrancó. Lo último que dijo el API:"; compose logs --tail 30 api; exit 1; }
  compose run --rm usuarios # con las tablas ya creadas, quita al API lo que no debe tocar
  if [ "$(value COMPOSE_PROFILES)" = mailpit ]; then
    compose up -d --wait mailpit
    echo "Correos:  http://localhost:$(port PUERTO_CORREO 8026)   (de prueba: no llegan a nadie)"
  fi
  echo "Piloto:   http://localhost:$(port PUERTO_WEB 8081)"
}
port() { local found; found=$(value "$1"); echo "${!1:-${found:-$2}}"; }
backup() {
  PGHOST=db PGPORT=5432 PGDATABASE=finanzas PGUSER=dueno PGPASSWORD=$(value DB_MIGRATION_PASSWORD) PGSSLMODE=disable \
    RESPALDO_RED="${PROJECT}_default" RESPALDO_DIR=backups/piloto bash ../db/respaldo.sh
}
running() { [ -n "$(compose ps -q --status running "$1" 2> /dev/null)" ]; }

docker info > /dev/null 2>&1 || { echo "Docker no está encendido: abre Docker Desktop y repite"; exit 1; }
case "${1:-levantar}" in
  levantar) prepare; start ;;
  actualizar)
    prepare
    for folder in .. "${CARPETA_WEB:-../../finanzas-web}"; do
      git -C "$folder" log -1 --format="$(basename "$(cd "$folder" && pwd)"): %h %s ($(git -C "$folder" branch --show-current))" 2> /dev/null || true
    done
    compose build # si no compila, el piloto sigue como estaba
    if docker volume inspect "${PROJECT}_datos" > /dev/null 2>&1; then
      compose up -d --wait db
      backup
    fi
    start ;;
  detener) compose --profile mailpit stop ;;
  copia) running db || { echo "El piloto está apagado: levántalo primero"; exit 1; }; backup ;;
  correo)
    [ -f "$ENV" ] || { echo "Aún no hay piloto: levántalo primero"; exit 1; }
    write_env
    [ "$(value COMPOSE_PROFILES)" = mailpit ] || compose rm -sf mailpit > /dev/null 2>&1 || true
    start ;;
  estado) compose ps -a --format 'table {{.Service}}\t{{.Status}}\t{{.Ports}}' ;;
  registro) compose logs -f --tail 100 api ;;
  *) sed -n '3,9p' piloto.sh; exit 1 ;;
esac
