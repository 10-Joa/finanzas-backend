#!/usr/bin/env bash
# Ejecuta las pruebas de DOMINIO y CASOS DE USO sin Gradle ni Maven Central (para entornos sin acceso a internet).
# Usa un Reactor/Spring simulados mínimos (carpeta stubs/): solo sirve para verificar la lógica de negocio, NO la capa
# Spring (controladores, repositorios R2DBC, filtros), que solo se valida con ./gradlew test y Postman.
# Requisitos (Ubuntu): sudo apt-get install -y openjdk-21-jdk-headless junit5 libassertj-core-java libslf4j-java
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$HERE/../.." && pwd); J=/usr/share/java
OUT=${TMPDIR:-/tmp}/finanzas-verify; rm -rf "$OUT"; mkdir -p "$OUT/main" "$OUT/test"
for jar in slf4j-api.jar assertj-core.jar junit-platform-console-standalone.jar; do
  [ -f "$J/$jar" ] || { echo "Falta $J/$jar. Instala: sudo apt-get install -y openjdk-21-jdk-headless junit5 libassertj-core-java libslf4j-java"; exit 1; }
done
cd "$REPO"
# main: dominio, puertos, casos de uso y puertas públicas (sin adaptadores Spring ni EventMetadata/shared.web)
find "$HERE/stubs" src/main/java/com/finanzas/shared/domain src/main/java/com/finanzas/shared/application \
     src/main/java/com/finanzas/identity/domain src/main/java/com/finanzas/identity/api src/main/java/com/finanzas/identity/application \
     src/main/java/com/finanzas/identity/adapter/out/security/InMemoryLoginAttemptTracker.java \
     src/main/java/com/finanzas/ledger/domain src/main/java/com/finanzas/ledger/api src/main/java/com/finanzas/ledger/application \
     src/main/java/com/finanzas/ledger/adapter/in/event src/main/java/com/finanzas/reports/application -name '*.java' | grep -v 'shared/application/EventMetadata' > "$OUT/main.txt"
javac -d "$OUT/main" -cp "$J/slf4j-api.jar" @"$OUT/main.txt" 2>&1 | grep -v '^Note' || true
CP="$OUT/main:$J/slf4j-api.jar:$J/slf4j-nop.jar:$J/assertj-core.jar:$J/junit-jupiter-api.jar:$J/junit-jupiter-engine.jar:$J/junit-platform-commons.jar:$J/junit-platform-engine.jar:$J/opentest4j.jar:$J/apiguardian-api.jar:$J/junit-jupiter-params.jar"
(find src/test/java/com/finanzas/identity -name '*.java' | grep -v '/adapter/'; find src/test/java/com/finanzas/shared/domain src/test/java/com/finanzas/ledger src/test/java/com/finanzas/reports/application src/test/java/com/finanzas/reports/support -name '*.java') > "$OUT/test.txt"
javac -d "$OUT/test" -cp "$CP" @"$OUT/test.txt" 2>&1 | grep -v '^Note' || true
java -jar "$J/junit-platform-console-standalone.jar" -cp "$OUT/main:$OUT/test:$J/slf4j-api.jar:$J/slf4j-nop.jar:$J/assertj-core.jar" \
     --scan-classpath "$OUT/test" --disable-banner --details=summary "$@" 2>&1 | grep -E 'tests found|tests successful|tests failed|MethodSource|=> '
