# Cómo retomar el proyecto (léelo primero)

> Este documento existe para que cualquier sesión de trabajo —tuya o de una IA con la conversación vacía— pueda continuar la implementación sin perder contexto. Se actualiza **al cerrar cada paso**. Última actualización: paso 5 entregado.

## 1. Qué es y en qué punto está

Servicio de **finanzas personales** (backend Spring Boot WebFlux + R2DBC + PostgreSQL, monolito modular hexagonal) y su contrato (`openapi.yaml`). Repo público: `https://github.com/10-Joa/finanzas-api`. Documentación en `docs/`: `00-INDICE` (mapa), `01-BD`, `02-API`, `03-BACK` (arquitectura y una sección «Gxx» por cada paso implementado), `04-FRONT` (guía para el frontend), `05-PLAN` (plan por pasos con su estado), `adr/` (decisiones).

| Paso | Contenido | Estado |
|---|---|---|
| 0, 1, 1b | Fundación; autenticación JWT RS256 con sesiones revocables | Hecho |
| 2 | Espacios, miembros e invitaciones; filtro `X-Workspace-Id` | Hecho (G12, ADR 0008) |
| 3 | Cuentas, estados de tarjeta, categorías (ledger A) | Hecho (G13, ADR 0009) |
| 4 | Movimientos, tipos de cambio, saldos (ledger B) | Hecho (G14, ADR 0010) |
| 5 | Reportes del Resumen y la Semana (reports A) | **Entregado; falta que lo pruebes** (G15, ADR 0011) |
| 6 en adelante | Ver `05-PLAN.md` (6 = gastos recurrentes y su job diario) | Pendiente |

**Qué hacer primero al retomar:** (1) `git pull` y confirmar con `./gradlew test` que todo está en verde; (2) ejecutar la colección Postman del último paso completa y en orden; (3) si el último paso estaba «pendiente de verificar», cerrar eso (marcarlo «Hecho» en `05-PLAN.md`); (4) leer en `05-PLAN.md` la sección del siguiente paso y la sección `G` del paso anterior; (5) seguir la sección 7 de este documento.

## 2. Cómo trabajamos (acuerdos con la persona dueña del proyecto)

- **Idioma:** todo en español (código de dominio, mensajes de error, comentarios, documentación, commits).
- **Cada paso se entrega como:** los cambios hechos directamente en el repositorio, **sin commit ni push**; un `PASO-N-LEEME.md` en la raíz (qué trae, cómo probarlo, qué se verificó y qué no, decisiones, pendientes), que es **solo para la persona y está en `.gitignore`**; y en él **los comandos de git**: rama `feat/paso-N-…` y commits por capas (`domain+api` → `application+adapter/out` → `adapter/in+shared+bootstrap` → `src/test postman tools` → `openapi.yaml docs`), con `git add` explícito por rutas. La persona hace los commits y los sube ella misma.
- **Documentación de cada paso:** una sección `Gxx` en `03-BACK.md`, un ADR nuevo si hubo decisiones, estado en `05-PLAN.md` (conteo de endpoints), `00-INDICE.md`, notas en `04-FRONT.md`, y este documento.
- **Postman por paso** (colección que se ejecuta completa en el Collection Runner, con una guarda que avisa si falta el token o venció; los tokens duran ~15 min). Se generan con los scripts de `tools/verificacion/generadores-postman/` (ver su uso en la sección 8).
- **Criterio:** la persona delega las decisiones de diseño («criterio de un senior»). Se decide, se explica el porqué en pocas líneas y se documenta. **No se cambia el contrato (`openapi.yaml`) sin avisar**; los cambios deben ser aditivos y mencionarse en el LEEME.
- **Honestidad:** no marcar un paso como «Hecho» hasta que la persona confirme que lo probó. Decir siempre qué NO se pudo verificar (ver sección 6).
- **Tamaño de los pasos:** si dos pasos juntos son demasiado, se hace uno. Se avisa del alcance antes de empezar.

## 3. Arquitectura y convenciones (resumen; detalle en `03-BACK.md`)

- **Monolito modular hexagonal.** Paquetes `com.finanzas.<módulo>.{domain,api,application.{port.in,port.out,service},adapter.{in,out}}` y `shared.{domain,application,web}`; `bootstrap` ensambla. Módulos hoy: `identity`, `ledger`, `reports`. `ArchitectureTest` (ArchUnit) impone: dominio puro (sin Spring ni Reactor), `application` no conoce adaptadores, los adaptadores de entrada solo usan puertos, y **los módulos solo se ven por su `api`** (ledger puede usar `identity.api`; los módulos nuevos de negocio no dependen entre sí salvo por `ledger.api`/`identity.api`).
- **Un caso de uso = una interfaz en `port.in` + un servicio package-private `@Service`** (a veces agrupados: `Manage…UseCase`). Los servicios devuelven `Mono`/`Flux`, validan **dentro de `Mono.defer`** y usan `TransactionRunner.inTransaction(...)` para lo que escribe en varias tablas.
- **Permisos:** los endpoints de negocio reciben `@CurrentWorkspace WorkspaceAccess access` (lo deja el filtro `WorkspaceResolverFilter` tras comprobar la membresía con `X-Workspace-Id`); cada caso de uso llama `RoleGuard.require(access, WorkspaceRole.EDITOR|VIEWER|OWNER)`. **El `workspaceId` nunca sale de un dato del cliente.** Toda sentencia SQL lleva `workspace_id`.
- **Errores:** excepciones de dominio con código del catálogo de `02-API.md`: `ValidationException(campo, mensaje)` → 400 `VALIDATION_ERROR`; `BusinessRuleException(código, mensaje)` → 422; `ConflictException` → 409; `NotFoundException` → 404; `ForbiddenException` → 403. **No inventar códigos fuera del catálogo.** Los comandos de entrada llevan `String` para tipos/enums (así un valor inválido responde `VALIDATION_ERROR` con el campo, no un error de Jackson).
- **Dinero:** `Money` (BigDecimal + moneda; el redondeo HALF_UP vive solo ahí; `convertTo` para cambiar de moneda). DTOs con `@Digits(integer=12, fraction=2)` en montos (evita desbordar `numeric(14,2)` y exponentes enormes). `@Positive` NO se usa donde el contrato pide 422.
- **Borrado:** lógico (`deleted_at`). Si algo con historial se «borra», se **archiva** (cuentas y categorías). Los nombres únicos no distinguen mayúsculas y solo cuentan lo no borrado.
- **Eventos de dominio:** se publican **después** de confirmar la transacción (`doOnSuccess` fuera de `inTransaction`), nunca dentro; un fallo del oyente se registra y no deshace lo guardado. Quién/qué petición: `EventMetadata.current()` (requestId, userId, workspaceId desde el MDC).
- **SQL con `DatabaseClient`:** `bindNull(nombre, Tipo.class)` para los opcionales (`bind` no acepta null); **cada parámetro nombrado se usa UNA sola vez** por sentencia (usar `:account` y `:account2` si hace falta repetir); los `UPDATE` que consumen algo (invitación, etc.) llevan la condición en el `WHERE` y devuelven filas afectadas (atómico).
- **Pruebas:** JUnit 5 + AssertJ, sin Mockito: fakes en memoria (`InMemory…Repository`, `RecordingEventPublisher`, `TestClock`), un `Scenario`/`LedgerScenario`/`TransactionFixture` que cablea los servicios, y `Expect.thrown(...)`. Cada regla de negocio tiene su prueba; se verifican **las reglas con mutaciones** (romper la regla y comprobar que alguna prueba falla).
- **Contrato primero:** `openapi.yaml` ya describe todos los endpoints (reglas, errores). Antes de implementar un paso, leer su contrato con el script de la sección 8.

## 4. Piezas reutilizables que ya existen (no reinventar)

| Pieza | Dónde | Para qué |
|---|---|---|
| `WorkspaceAccess`, `WorkspaceRole`, `RoleGuard`, `@CurrentWorkspace` | `identity.api`, `shared.web` | Espacio activo y rol en cada petición |
| `WorkspaceSettingsProvider` → `WorkspaceSettings(baseCurrency, timezone, weekStartsOn, cardCriterion)` | `identity.api` | Moneda base, «hoy», inicio de semana y criterio de tarjetas del espacio |
| `PostgresDatabase` | `src/test/.../support` | PostgreSQL real para probar repositorios R2DBC (ver `R2dbcReportQueryTest`) |
| `ReportQueryPort`, `R2dbcReportQuery` | `reports` | El paso 10 los amplía; los fragmentos SQL del criterio de tarjetas ya están ahí |
| `WorkspaceCreatedEvent` | `identity.api` | Reaccionar a un espacio nuevo (ledger siembra categorías) |
| `LedgerFacade`, `NewTransaction`, `RegisteredTransaction` | `ledger.api` | **Único modo** en que proyectos, ahorro y cuotas escriben dinero |
| `TransactionPostedEvent` | `ledger.api` | Metas de ahorro, auditoría, etc. (solo cuando un movimiento pasa a contar) |
| `AccountUsageContributor` | `ledger.api` | recurring/installments/savings la implementan para impedir borrar una cuenta que usan (409 `ACCOUNT_IN_USE`) |
| `EventMetadata` | `shared.application` | requestId/userId/workspaceId en oyentes (auditoría) |
| `Money`, `DateRange`, `UserId`, `WorkspaceId` | `shared.domain` | Valores del dominio |
| `ExchangeRateLookup`, `LedgerContext` (package-private) | `ledger.application.service` | Tipo de cambio efectivo y «hoy»/moneda base; si otro módulo los necesita, exponerlos por `ledger.api`, no copiarlos |
| Categorías iniciales por nombre | `DefaultCategories` | «Proyectos» e «Intereses y comisiones» las usan los pasos 7 y 8: **buscarlas por nombre y, si no existen, crearlas** |

## 5. Entorno de trabajo

- Se trabaja en el equipo de la persona (Windows 11), con acceso a Maven Central, JDK 25, Docker y Node: `./gradlew test`, Testcontainers y las colecciones de Postman **se ejecutan antes de entregar**.
- **No usar la base de desarrollo** (`finanzas-postgres`, puerto 5432) para verificar: `run-postman.sh` y Testcontainers levantan contenedores temporales y los eliminan.
- Sin acceso a Maven Central (una sesión de chat, por ejemplo) queda el **arnés** `run-tests.sh` + `sql-check.sh`, que simula Reactor y Spring. No verifica controladores, DTOs, filtros, repositorios R2DBC ni `ArchitectureTest`; en ese caso hay que decirlo en el LEEME.

## 6. Deuda conocida y decisiones abiertas

1. **Tests de repositorio con Testcontainers:** la base ya está (`PostgresDatabase`, desde el paso 5) y `reports` la usa. Faltan pruebas propias para los repositorios de `identity` y `ledger`, que hoy cubre solo Postman. Cada paso nuevo debe traer las suyas.
2. **Reactivar cuentas/categorías archivadas**: `AccountInput`/`CategoryInput` no llevan `archived`. Si se necesita, campo opcional (cambio aditivo del contrato).
3. **`GET /me/invitations` es informativo** (no trae token ni id); la invitación se acepta solo con el enlace. Ver ADR 0008.
4. **Tipo de cambio escrito en un movimiento no se guarda** como tipo de cambio del día; la sugerencia «último usado» sale de `POST /exchange-rates`. Decisión abierta (cambio pequeño y aditivo).
5. **Carrera al invitar** al mismo correo a la vez podría dejar dos pendientes (no hay índice único parcial). Revisar en el paso 13.
6. **Auditoría de cambios** (paso 12): hoy solo existe `TransactionPostedEvent`; harán falta eventos de edición y de borrado de movimientos (y de cuentas/categorías si se quiere).
7. **`EventMetadata`/propagación al MDC** (`RequestIdContext`, `WorkspaceResolverFilter`): escritas pero solo verificables en el entorno real (`EventMetadataTest`, `WorkspaceResolverFilterTest`).
8. **`amount_base` no guarda su moneda base**: cambiar la moneda base de un espacio no recalcula lo guardado.
9. **Retiro de efectivo desde una tarjeta** (transferencia de la tarjeta a otra cuenta): los reportes no lo cuentan como ingreso (ADR 0011).
10. **La colección del paso 1 no corre sola**: necesita pegar el token de recuperación que sale en el log y su carpeta Salud usa `localhost:8080` fijo.

## 7. Cómo continuar con el siguiente paso (paso 6: gastos recurrentes)

1. Leer la sección del paso en `05-PLAN.md` y sus rutas en `openapi.yaml` (`/recurring-rules…`; usar el script de la sección 8 para listar reglas y errores). Mirar también las pantallas en PNG si la persona las tiene a mano: resuelven dudas que el texto no.
2. El dinero se registra **solo con `LedgerFacade`**, con una clave de idempotencia por regla y periodo: así el job diario puede repetirse sin duplicar.
3. `recurring` debe implementar `AccountUsageContributor` (409 `ACCOUNT_IN_USE`). «Hoy» sale de `WorkspaceSettings.timezone`: el job recorre espacios con zonas distintas.
4. Escribir las pruebas del repositorio con `PostgresDatabase` y la colección `gen_paso6.py` a partir de `gen_paso5.py`.
5. Entregar como dice la sección 2. Pasos 7–13: ver `05-PLAN.md`; cuotas, ahorro y proyectos también escriben con `LedgerFacade`; auditoría (12) escucha eventos con `EventMetadata`; el 13 es endurecimiento.

## 8. Herramientas del repo (`tools/verificacion/`, no forman parte del build de Gradle)

| Archivo | Uso |
|---|---|
| `run-tests.sh` | `bash tools/verificacion/run-tests.sh` → compila dominio, puertos, casos de uso y pruebas con stubs y ejecuta JUnit. Requiere `openjdk-21-jdk-headless junit5 libassertj-core-java libslf4j-java` (apt). Si se añade un módulo nuevo, incluir sus carpetas (`domain`, `api`, `application`) en la lista de `find` del script |
| `sql-check.sh` + `sqlcheck_paso4.py` | Arranca PostgreSQL local, carga `db/finanzas-schema.sql` y ejecuta las sentencias **extraídas del código Java** con binding tipado (`PREPARE/EXECUTE`). Plantilla para validar el SQL de cada paso nuevo (`javasql.py` extrae las sentencias; `pgrun.py` las ejecuta y exige que cada parámetro nombrado aparezca una vez) |
| `run-postman.sh` | `bash tools/verificacion/run-postman.sh 5` (o `2 3 4 5`) → compila, levanta un PostgreSQL temporal y el API en otro puerto, ejecuta las colecciones con newman y limpia todo |
| `stubs/` | Reactor (`Mono`/`Flux` perezosos y mínimos) y anotaciones de Spring. Si el código nuevo usa otro operador de Reactor, añadirlo al stub (solo para verificar lógica, la semántica real es la de Reactor) |
| `generadores-postman/gen_paso{2,3,4,5}.py` | Generan las colecciones: `cd postman && python3 ../tools/verificacion/generadores-postman/gen_paso5.py`. Cada uno define las peticiones con sus pruebas, la guarda de token y las variables. Copiar el último como base del paso siguiente |

**Listar las reglas del contrato de un paso** (leer antes de implementar):

```python
import yaml
d = yaml.safe_load(open('src/main/resources/static/openapi.yaml', encoding='utf-8'))
for p, ops in d['paths'].items():
    if p.startswith('/reports'):   # cambiar el prefijo
        for m, op in ops.items():
            if m in ('get', 'put', 'post', 'delete'):
                desc = op.get('description', ''); i = desc.find('**Reglas'); j = desc.find('**Cómo probarlo')
                print(m.upper(), p, op.get('operationId')); print(desc[i:j]); print(op.get('parameters'))
```

## 9. Errores que ya se cometieron (para no repetirlos)

- Dos interfaces con un método de igual firma no se pueden implementar en una clase (renombrar: `hasTransactionsInCategory`).
- `Mono.then(otraConsulta)` arma la segunda consulta **al ensamblar**: si depende de lo anterior, envolver en `Mono.defer`.
- `DatabaseClient.bind(nombre, null)` falla: usar `bindNull`. Reutilizar un parámetro nombrado dos veces es frágil: no hacerlo.
- Una tabla que no guarda la moneda (`transactions`) exige unir con `accounts` al leer; `amount_base` no dice su moneda base.
- No usar APIs de AssertJ o Java más nuevos que los del arnés sin comprobar (por ejemplo `singleElement()` no existe en AssertJ 3.14).
- La moneda de «hoy» depende de la zona del espacio: usar `clock.instant().atZone(zona).toLocalDate()` (no `LocalDate.now(clock)`).
- En Postman: los tokens caducan (~15 min), las variables de colección quedan vacías al importar de nuevo, y hay que ejecutar la colección **entera y en orden**.
- Documentación duplicada por retomar a medias: antes de escribir un ADR o una sección `G`, comprobar que no exista ya (`ls docs/adr`, `grep -n '^## G' docs/03-BACK.md`).
