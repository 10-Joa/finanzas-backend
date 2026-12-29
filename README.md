# finanzas-api

Backend de **Finanzas Personales**: Spring Boot 4.2 (WebFlux) + R2DBC + PostgreSQL, Java 25, Gradle. Monolito modular con arquitectura hexagonal.

## Requisitos

- JDK 25 (por ejemplo Temurin 25) y IntelliJ reciente.
- Docker Desktop (para PostgreSQL).

## Arrancar

```bash
# 1. Base de datos (una sola vez)
docker run -d --name finanzas-postgres -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p 5432:5432 -v finanzas_pgdata:/var/lib/postgresql/data postgres:17

# 2. API (crea o actualiza las tablas al arrancar)
./gradlew bootRun        # Windows: gradlew.bat bootRun
./gradlew test
```

Para probar los correos (invitaciones y recuperación de contraseña) sin enviarlos de verdad, usa Mailpit y arranca el API con `MAIL_ENABLED=true`; los mensajes se ven en http://localhost:8025:

```bash
docker run -d --name finanzas-mailpit -p 1025:1025 -p 8025:8025 axllent/mailpit
```

Para enviarlos de verdad, copia `.env.example` como `.env`, completa los datos de Gmail o Resend y reinicia el API. `.env` no se sube.

Las colecciones de Postman están en `postman/`. `bash postman/run-postman.sh 6` ejecuta la del paso 6 contra una base temporal.

| Qué | URL |
|---|---|
| Swagger UI (contrato completo) | http://localhost:8080/swagger-ui.html |
| Contrato OpenAPI | http://localhost:8080/openapi.yaml |
| Salud | http://localhost:8080/actuator/health/readiness |

El contrato describe los 131 endpoints, todos implementados. Cómo configurarlo para publicarlo: `docs/07-DESPLIEGUE.md`.

## Prueba piloto

`bash piloto/piloto.sh` levanta la web, el API y la base como si estuvieran publicados, en http://localhost:8081 y con sus propios datos: `piloto/README.md`. Sus datos se guardan con `bash piloto/piloto.sh copia` y se recuperan con `bash piloto/piloto.sh restaurar`.

## Estructura

`src/main/java/com/finanzas/<módulo>/{api, domain, application/{port/in, port/out, service}, adapter/{in, out}}`. Módulos: `identity`, `ledger`, `recurring`, `installments`, `projects`, `savings`, `reports`, `imports`, `budgets`, `audit`, `backups`, más `shared` y `bootstrap`. Cada paquete tiene un `package-info.java` que explica qué va ahí. Las reglas de arquitectura se verifican en `ArchitectureTest`.

## Documentación

`docs/`: `00-INDICE.md` (contexto), `01-BD.md`, `02-API.md`, `03-BACK.md` y `adr/` (decisiones). El contrato vive en `src/main/resources/static/openapi.yaml`.

## Convenciones

- Commits: Conventional Commits (`feat(identity): ...`, `fix(ledger): ...`, `docs: ...`, `test: ...`, `chore: ...`).
- Una rama por paso del plan (`feat/paso-1-auth`) y merge a `main` cuando el build y las pruebas pasan.
- Nunca subir secretos: `.env` y `application-local.*` están en `.gitignore`.
