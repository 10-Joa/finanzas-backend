# Herramientas de verificación (no forman parte del build)

Sirven para verificar la lógica de negocio y el SQL en entornos **sin acceso a Maven Central** (por ejemplo, una sesión de IA). Con acceso normal basta `./gradlew test`.

- `bash tools/verificacion/run-tests.sh`: pruebas de dominio y casos de uso con un Reactor/Spring simulados (`stubs/`).
- `bash tools/verificacion/sql-check.sh`: valida el SQL de los repositorios del paso 4 contra un PostgreSQL real con `db/finanzas-schema.sql`.
- `bash tools/verificacion/run-postman.sh 5`: ejecuta las colecciones de Postman indicadas contra el API real y un PostgreSQL temporal (Docker, JDK 25 y Node). No toca la base de desarrollo.
- `generadores-postman/`: scripts que generan las colecciones de `postman/`.

Detalle y límites: `docs/06-CONTINUAR.md`, secciones 5 y 8.
