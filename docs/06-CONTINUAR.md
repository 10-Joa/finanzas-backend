# Cómo retomar el proyecto (léelo primero)

> Este documento existe para que cualquier sesión de trabajo —tuya o de una IA con la conversación vacía— pueda continuar la implementación sin perder contexto. Se actualiza **al cerrar cada paso**. Última actualización: paso 30 (español e inglés) hecho; backend completo.

## 1. Qué es y en qué punto está

Servicio de **finanzas personales** (backend Spring Boot WebFlux + R2DBC + PostgreSQL, monolito modular hexagonal) y su contrato (`openapi.yaml`). Repo público: `https://github.com/10-Joa/finanzas-backend`. Documentación en `docs/`: `00-INDICE` (mapa), `01-BD`, `02-API`, `03-BACK` (arquitectura y una sección «Gxx» por cada paso implementado), `04-FRONT` (guía para el frontend), `05-PLAN` (plan por pasos con su estado), `adr/` (decisiones).

| Paso | Contenido | Estado |
|---|---|---|
| 0, 1, 1b | Fundación; autenticación JWT RS256 con sesiones revocables | Hecho |
| 2 | Espacios, miembros e invitaciones; filtro `X-Workspace-Id` | Hecho (G12, ADR 0008) |
| 3 | Cuentas, estados de tarjeta, categorías (ledger A) | Hecho (G13, ADR 0009) |
| 4 | Movimientos, tipos de cambio, saldos (ledger B) | Hecho (G14, ADR 0010) |
| 5 | Reportes del Resumen y la Semana (reports A) | Hecho (G15, ADR 0011) |
| 6 | Gastos recurrentes y su job diario | Hecho (G16, ADR 0012) |
| 7 | Compras en cuotas | Hecho (G17, ADR 0013) |
| 8 | Proyectos, áreas, trabajos y pagos | Hecho (G18, ADR 0014) |
| 9A | Metas de ahorro: ficha, lugares, rubros, aportes y resumen | Hecho (G19, ADR 0015) |
| 9B | Metas de ahorro: avance, simulador, opciones por plazo y foto | Hecho (G20, ADR 0016) |
| 10 | Reportes completos y exportación CSV; quitar la foto de una meta | Hecho (G21, ADR 0017) |
| 11 | Presupuestos e importación CSV o Excel | Hecho (G22, ADR 0018) |
| 12 | Historial de cambios | Hecho (G23, ADR 0019) |
| 13 | Cierre: sesiones, límites, Flyway, producción | Hecho (G24, ADR 0020) |
| 14 | Envío real de correos | Hecho (G25, ADR 0021) |
| 15 | Correcciones de la revisión de seguridad | Hecho (G26, ADR 0022) |
| 16 | Confirmar el correo al registrarse | Hecho (G27, ADR 0023) |
| 17 | Correcciones de la segunda revisión | Hecho (G28, ADR 0024) |
| 18 | Margen al renovar la sesión y contrato detallado | Hecho (G29, ADR 0025) |
| 19 | Cambiar la contraseña quita el bloqueo de inicio de sesión | Hecho (G30, ADR 0024) |
| 20 | Reactivar cuentas y categorías, y borrar una cuenta con sus movimientos | Hecho (G31, ADR 0026) |
| 21 | Tipos de cuenta propios, y el mismo nombre con otro tipo o moneda | Hecho (G32, ADR 0027) |
| 22 | Corregir el tipo de cambio de un día, y espacios sin categorías iniciales | Hecho (G33, ADR 0028 y 0029) |
| 23 | Registrar un recurrente antes de su día | Hecho (G34, ADR 0030) |
| 24 | El presupuesto del proyecto es el total que puso la persona | Hecho (G35, ADR 0031) |
| 25 | El monto de una meta es el que puso la persona | Hecho (G36, ADR 0032) |
| 26 | Cambiar mi nombre, y un historial que dice de cuál se trata | Hecho (G37, ADR 0033) |
| 27 | Eliminar mi cuenta o un espacio, con 14 días para arrepentirse, y cuentas sin espacio por defecto | Hecho (G38, ADR 0034 a 0037) |
| 28 | Copia de seguridad, y marcar cuotas dentro del pago de la tarjeta | Hecho (G39, ADR 0038 y 0039) |
| 29 | Color de la app en la cuenta, y crear la base a mano (`db/README.md`) | Hecho (G40, ADR 0040 y 0041) |
| 30 | Mensajes y correos en inglés, y el idioma en la cuenta | Hecho (G41, ADR 0042) |
| F0 | Frontend: fundación de `finanzas-web` | Hecho |
| F1 | Frontend: acceso y sesión | Hecho |
| F2 | Frontend: espacios y ajustes | Hecho |
| F3 | Frontend: cuentas y categorías | Hecho |
| F4A | Frontend: registrar y editar movimientos | Hecho |
| F4B | Frontend: Semana y Resumen | Hecho |
| F5 | Frontend: cuotas y fijos | Hecho |
| F6 | Frontend: proyectos | Hecho |
| F7 | Frontend: metas de ahorro | Hecho |
| F8 | Frontend: reportes | Hecho |
| F9 | Frontend: presupuestos, importación e historial | Hecho |
| F10 | Frontend (`finanzas-web/docs/01-CONTINUAR.md`) | **Siguiente** |

**Qué hacer primero al retomar:** (1) `git pull` y confirmar con `./gradlew test` que todo está en verde; (2) ejecutar la colección Postman del último paso completa y en orden; (3) si la persona encontró un fallo al probarlo, corregirlo primero; (4) leer en `05-PLAN.md` la sección del siguiente paso y la sección `G` del paso anterior; (5) seguir la sección 7 de este documento.

## 2. Cómo trabajamos (acuerdos con la persona dueña del proyecto)

- **Idioma:** todo en español (código de dominio, mensajes de error, comentarios, documentación, commits). Cada mensaje nuevo lleva su inglés en `resources/i18n/en.txt`; `TranslationsTest` avisa si falta.
- **Cada paso se entrega como:** los cambios hechos directamente en el repositorio, **sin commit ni push**; un `PASO-N-LEEME.md` en la raíz (qué trae, cómo probarlo, qué se verificó y qué no, decisiones, pendientes), que es **solo para la persona y está en `.gitignore`**; y en él **los comandos de git**: rama `feat/paso-N-…` y commits por capas (`domain+api` → `application+adapter/out` → `adapter/in+shared+bootstrap` → `src/test postman` → `openapi.yaml docs`), con un `git add` que nombre **cada archivo con su ruta completa** (nunca carpetas), incluidos todos los de `docs/`; antes de entregar se comprueba que no quede ninguno fuera. La persona hace los commits y los sube ella misma.
- **Documentación de cada paso:** una sección `Gxx` en `03-BACK.md`, un ADR nuevo si hubo decisiones, estado en `05-PLAN.md` (conteo de endpoints), `00-INDICE.md`, notas en `04-FRONT.md`, y este documento.
- **Tras añadir una migración**, ejecuta `python db/generar.py`: la base también debe poder crearse a mano, sin el backend. `ManualDatabaseTest` lo comprueba.
- **Antes de entregar un paso que cambie el contrato o una regla**, ejecuta también todas las colecciones de Postman, no solo `./gradlew test`: la CI las corre y dependen de los valores del contrato.
- **Postman por paso** (la persona envía las peticiones **una a una** en la app; la colección debe servir así y también completa en el Collection Runner: nada de `setNextRequest`; si hay que esperar algo, se espera en el script previo. Lleva una guarda que avisa si falta el token o venció; los tokens duran ~15 min). Se generan con los scripts de `postman/generadores/` (ver su uso en la sección 8).
- **Criterio:** la persona delega las decisiones de diseño («criterio de un senior»). Se decide, se explica el porqué en pocas líneas y se documenta. **No se cambia el contrato (`openapi.yaml`) sin avisar**; los cambios deben ser aditivos y mencionarse en el LEEME.
- **Estado:** cada paso se entrega **ya marcado «Hecho»** en la documentación, para que entre en su mismo commit. Antes hay que ejecutar aquí la suite completa y todas las colecciones de Postman; lo que no se pudo verificar se dice siempre en el LEEME.
- **Errores encontrados:** si algo ya entregado está mal, se corrige en el mismo paso, con su prueba, y se avisa en el LEEME.
- **Tamaño de los pasos:** si dos pasos juntos son demasiado, se hace uno. Se avisa del alcance antes de empezar.

## 3. Arquitectura y convenciones (resumen; detalle en `03-BACK.md`)

- **Monolito modular hexagonal.** Paquetes `com.finanzas.<módulo>.{domain,api,application.{port.in,port.out,service},adapter.{in,out}}` y `shared.{domain,application,web}`; `bootstrap` ensambla. Módulos hoy: `identity`, `ledger`, `reports`, `recurring`, `installments`, `projects`, `savings`, `budgets`, `imports`, `audit`. `ArchitectureTest` (ArchUnit) impone: dominio puro (sin Spring ni Reactor), `application` no conoce adaptadores, los adaptadores de entrada solo usan puertos, y **los módulos solo se ven por su `api`** (ledger puede usar `identity.api`; los módulos nuevos de negocio no dependen entre sí salvo por `ledger.api`/`identity.api`).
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
| `ReportQueryPort`, `R2dbcReportQuery` | `reports` | Consultas de solo lectura; los fragmentos SQL del criterio de tarjetas y el gasto por categoría ya están ahí (útiles para presupuestos) |
| `WorkspaceCreatedEvent` | `identity.api` | Reaccionar a un espacio nuevo (ledger siembra categorías) |
| `LedgerFacade`, `NewTransaction`, `RegisteredTransaction` | `ledger.api` | **Único modo** en que proyectos, ahorro y cuotas escriben dinero |
| `TransactionPostedEvent` | `ledger.api` | Metas de ahorro, auditoría, etc. (solo cuando un movimiento pasa a contar) |
| `AccountUsageContributor` | `ledger.api` | recurring, installments y savings la implementan para impedir borrar una cuenta que usan (409 `ACCOUNT_IN_USE`) |
| `CategoryUsageContributor` | `ledger.api` | Igual que el anterior, para categorías: la que está en uso se archiva en vez de borrarse |
| `LedgerFacade.checkReferences` y `registerScheduled` | `ledger.api` | Comprobar cuenta y categoría al programar dinero, y registrarlo aunque la categoría se haya archivado después |
| `LedgerFacade.findAccount`, `findExchangeRate`, `expenseCategoryNamed` | `ledger.api` | Consultar una cuenta, un tipo de cambio o una categoría por nombre (la crea si falta) |
| `ProjectLinkValidator` | `ledger.api` | Lo implementa projects: ledger lo llama antes de vincular un movimiento a un proyecto |
| `TransactionDeletionParticipant` | `ledger.api` | Corregir lo propio cuando se borra el movimiento que lo pagó |
| `TransactionUpdateParticipant` | `ledger.api` | Lo mismo cuando se edita: actualizar lo propio o rechazar el cambio |
| `TransactionRunner.afterCommit` | `shared.application` | Ejecutar algo solo si se confirma la transacción, aunque esté anidada |
| `WorkspaceOwnerAccess` | `identity.api` | Actuar a nombre de la persona dueña del espacio en tareas programadas (nunca en una petición) |
| `RecurringTransactionsJob`, `SchedulingConfig` | `recurring`, `bootstrap` | Modelo para otras tareas programadas |
| `ChangeLog`, `ChangeSet` | `shared` | Dejar un cambio en el historial: **toda escritura nueva debe llamarlo** |
| `LedgerCatalog`, `TransactionImporter` | `ledger.api` | Cuentas y categorías del espacio; registrar muchos movimientos de una vez |
| `TransactionOwner` | `ledger.api` | Impedir que se restaure un movimiento que pertenece a otro módulo |
| `RequestLimiter`, `RateLimitFilter` | `shared` | Límites por clave y por IP |
| `Uploads` | `shared.web` | Leer un archivo subido con tope de tamaño |
| `postman/generadores/comun.py` | `postman` | Piezas comunes de las colecciones |
| `EventMetadata` | `shared.application` | requestId/userId/workspaceId en oyentes (auditoría) |
| `Money`, `DateRange`, `UserId`, `WorkspaceId` | `shared.domain` | Valores del dominio |
| `ExchangeRateLookup`, `LedgerContext` (package-private) | `ledger.application.service` | Tipo de cambio efectivo y «hoy»/moneda base; si otro módulo los necesita, exponerlos por `ledger.api`, no copiarlos |
| Categorías por nombre | `LedgerFacade.expenseCategoryNamed` | «Proyectos» e «Intereses y comisiones»: las busca por nombre y, si no existen, las crea. Ningún espacio nace con ellas (ADR 0029) |

## 5. Entorno de trabajo

- Se trabaja en el equipo de la persona (Windows 11), con acceso a Maven Central, JDK 25, Docker y Node: `./gradlew test`, Testcontainers y las colecciones de Postman **se ejecutan antes de entregar**.
- **No usar la base de desarrollo** (`finanzas-postgres`, puerto 5432) para verificar: `run-postman.sh` y Testcontainers levantan contenedores temporales y los eliminan.
- La carpeta `tools` (un arnés que simulaba Spring y Reactor para sesiones sin acceso al repositorio) se eliminó en el paso 6; si hiciera falta, está en el historial de git.

## 6. Deuda conocida y decisiones abiertas

1. **Base de datos:** los cambios van en una migración nueva (`V15__…`), nunca en una ya publicada. `FinanzasApiApplicationTests` arranca la aplicación contra un contenedor temporal.
2. **Reactivar cuentas/categorías archivadas**: resuelto en el paso 20 (ADR 0026).
3. **`GET /me/invitations` es informativo** (no trae token ni id); la invitación se acepta solo con el enlace. Ver ADR 0008.
4. **Tipo de cambio escrito en un movimiento**: resuelto en el paso 22 (ADR 0028). El servidor no lo guarda solo; lo hace la web con `PUT /exchange-rates`.
5. **Límites en memoria:** el de peticiones por IP y el de intentos de login valen para una sola instancia. Con varias, haría falta un almacén compartido.
6. **Correo real:** hecho (ADR 0021). No publicar con `MAIL_ENABLED=false`, porque los enlaces de recuperación quedarían en el log. Al tener dominio, pasar de Gmail a Resend.
7. **`EventMetadata`/propagación al MDC** (`RequestIdContext`, `WorkspaceResolverFilter`): escritas pero solo verificables en el entorno real (`EventMetadataTest`, `WorkspaceResolverFilterTest`).
8. **`amount_base` no guarda su moneda base**: cambiar la moneda base de un espacio no recalcula lo guardado.
9. **Retiro de efectivo desde una tarjeta** (transferencia de la tarjeta a otra cuenta): los reportes no lo cuentan como ingreso (ADR 0011; caso explicado en `05-PLAN.md`, paso 5).
10. **Una regla recurrente que falla de forma permanente** (por ejemplo, cuenta en dólares sin tipo de cambio) solo se ve en el log; el contrato no tiene un campo para mostrarlo. Decisión abierta (cambio aditivo).
11. **La compra de un plan de cuotas no se borra**, aunque esté terminado (409 `TRANSACTION_IN_USE`): primero se borran los pagos y el plan. Editarla no cambia el plan, igual que con los pagos (ADR 0013).
12. **`EMAIL_VERIFICATION=false` es solo para pruebas:** las cuentas nacen confirmadas. Las colecciones 1 a 14 lo necesitan, porque registran cuentas `@correo.com`, un dominio real. Al publicar debe quedar en `true`. **Pendiente para las pruebas de extremo a extremo con el front:** el flujo completo con correo real (registro, confirmar, invitar y aceptar). Con Gmail se comprobó que el correo de confirmación llega; el resto, con Mailpit.
13. **El registro responde `AUTH_EMAIL_TAKEN`**, que revela si un correo tiene cuenta. Es cómodo y habitual; el límite por IP frena las consultas en masa. Aceptado.
14. **Listas sin paginar** (tipos de cambio, planes de cuotas, proyectos; ARQ-04): paginarlas cambia el contrato. Con el uso de una familia no hace falta.
15. **Al publicar hay que crear el despliegue y el perfil `prod`** (hubo una primera versión y se retiró). Requisitos, con los códigos de los hallazgos de la revisión (informe interno, solo en local):
    - Solo el proxy (HTTPS) publica puertos. Debe borrar la cabecera `Forwarded` que envíe el cliente (SEC-06, **alta**).
    - `server.request.header.forwarded.strategy` (en Boot 4.2 sustituye a `server.forward-headers-strategy`, obsoleta), para que el límite por IP vea a cada persona y no al proxy, secretos sin valor por defecto, claves JWT sin autogenerar, Swagger apagado (`/openapi.yaml` puede seguir público: SEC-17, aceptado), logs JSON y actuator en un puerto interno.
    - Un usuario de PostgreSQL para Flyway y otro con menos permisos para el API (SEC-16).
    - No arrancar si el correo está activo y faltan `MAIL_HOST` o `MAIL_FROM` (ARQ-05).
    - No arrancar tampoco si el correo o su confirmación están desactivados, las claves JWT se autogeneran o `FRONTEND_URL` no es HTTPS (ARQ-08). `baseline-on-migrate: false`. Sin `RATE_LIMIT_MAX_REGISTRATIONS`, y `DAILY_EMAILS` por debajo del tope del proveedor.
    - Imágenes con versión fija (el `Dockerfile` ya las tiene) y prueba de carga con la memoria del servidor (ARQ-02).
    - Copias programadas y restauración que vuelva a iniciar el API si falla (ARQ-07). Añadir la carpeta de despliegue a `.dockerignore`, y sus secretos y copias a `.gitignore`.

## 7. Cómo continuar (frontend)

1. El backend está completo. El frontend sigue en `finanzas-web`: leer allí `docs/01-CONTINUAR.md`.
2. Las pantallas `/reset-password` e `/invitations` leen el token del fragmento (`#token=…`): son las que abren los correos.
3. Al invitar, si `emailSent` es `false`, mostrar el enlace para compartirlo.
4. Publicación: requisitos en la sección 6, punto 15.

## 8. Herramientas del repo (`postman/`)

| Archivo | Uso |
|---|---|
| `run-postman.sh` | `bash postman/run-postman.sh 10` (o `1 2 3 4 5 6 7 8 9a 9b 10 11 12 13 14 17 18 19`; la 16 va sola) → compila, levanta PostgreSQL y Mailpit temporales y el API en otro puerto, ejecuta las colecciones con newman y limpia todo. Para ejecutar varias a la vez, cambiar `PG_PORT`, `API_PORT`, `SMTP_PORT` y `MAIL_UI_PORT`, y usar `SKIP_BUILD=1` tras un `./gradlew bootJar` |
| `generadores/gen_paso{2,3,4,5,6,7,8,9a,9b,10,11,12,13,14,16,17,18,19}.py` | Generan las colecciones: `cd postman && python generadores/gen_paso13.py`. Desde el 11 comparten `comun.py`. Copiar el último como base del paso siguiente. La colección 1 no tiene generador: se edita el JSON |

La colección 1 lee el token de recuperación desde **Mailpit** (`mailUrl`, http://localhost:8025) y necesita el API con `MAIL_ENABLED=true`; sin Mailpit omite solo ese paso.

**Listar las reglas del contrato de un paso** (leer antes de implementar):

```python
import yaml
d = yaml.safe_load(open('src/main/resources/static/openapi.yaml', encoding='utf-8'))
for p, ops in d['paths'].items():
    if p.startswith(('/budgets', '/imports')):   # cambiar el prefijo
        for m, op in ops.items():
            if m in ('get', 'put', 'post', 'delete'):
                desc = op.get('description', ''); i = desc.find('**Reglas'); j = desc.find('**Cómo probarlo')
                print(m.upper(), p, op.get('operationId')); print(desc[i:j]); print(op.get('parameters'))
```

## 9. Errores que ya se cometieron (para no repetirlos)

- **Secretos:** antes de entregar, revisar el **contenido** de los archivos y no solo sus nombres. Una clave real llegó a `.env.example` y se publicó.
- Dos interfaces con un método de igual firma no se pueden implementar en una clase (renombrar: `hasTransactionsInCategory`).
- `Mono.then(otraConsulta)` arma la segunda consulta **al ensamblar**: si depende de lo anterior, envolver en `Mono.defer`.
- `DatabaseClient.bind(nombre, null)` falla: usar `bindNull`. Reutilizar un parámetro nombrado dos veces es frágil: no hacerlo.
- Una tabla que no guarda la moneda (`transactions`) exige unir con `accounts` al leer; `amount_base` no dice su moneda base.
- No usar APIs de AssertJ o Java más nuevos que los del arnés sin comprobar (por ejemplo `singleElement()` no existe en AssertJ 3.14).
- La moneda de «hoy» depende de la zona del espacio: usar `clock.instant().atZone(zona).toLocalDate()` (no `LocalDate.now(clock)`).
- En Postman: los tokens caducan (~15 min), las variables de colección quedan vacías al importar de nuevo, y hay que ejecutar la colección **entera y en orden**.
- Una prueba que registra más de 10 cuentas necesita `app.rate-limit.max-registrations`: con el `.env` de desarrollo pasa sin él, y en la CI no.
- Documentación duplicada por retomar a medias: antes de escribir un ADR o una sección `G`, comprobar que no exista ya (`ls docs/adr`, `grep -n '^## G' docs/03-BACK.md`).
- Enviar a medias la carpeta 00 de una colección daba 400 sin explicación: `BAD_REQUEST` si falta un id (se envía `{{variable}}` tal cual) o `VALIDATION_ERROR` si es de otro espacio. Desde `gen_paso10.py` la colección renueva el token sola, borra los ids viejos y dice qué petición falta. Esos scripts van en **cada petición**: el script general de la colección no llenó las fechas en el Postman de la persona, aunque en newman sí. **Cada título termina con la respuesta esperada**, por ejemplo «(201)».
- En los scripts de Postman no existe `Intl` (newman): calcular las fechas de Lima restando 5 horas a UTC.
