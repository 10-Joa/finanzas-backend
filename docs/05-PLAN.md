# Plan de implementación y continuidad

> Documento de **planificación** del proyecto Finanzas Personales · versión 1.0.
> Sirve para retomar el trabajo en un chat nuevo sin leer el historial: dice qué está hecho, qué sigue, cómo se trabaja y qué decisiones siguen abiertas. Índice general: `00-INDICE.md`.

## 1. Cómo retomar en un chat nuevo

1. Adjunta `00-INDICE.md`, **este documento** y el de la capa que vas a tocar (`03-BACK.md` para el backend; `02-API.md` y `openapi.yaml` si trabajas el contrato; `01-BD.md` si tocas tablas; `04-FRONT.md` para el frontend).
2. Pasa el enlace del repositorio (público): https://github.com/10-Joa/finanzas-backend. Con él se puede revisar el código real.
3. Indica el paso (por ejemplo «paso 2») y pega el resultado de la última verificación o el error, si lo hubo.

Plantilla de mensaje:

> Continuamos el proyecto Finanzas Personales. Adjunto `00-INDICE.md`, `05-PLAN.md` y `03-BACK.md`. El repo es https://github.com/10-Joa/finanzas-backend. Quiero hacer el **paso N** del plan (descríbelo con el nombre del paso). Respeta las reglas de trabajo, el contrato `openapi.yaml` y la arquitectura de los documentos, entrégalo como paquete listo para copiar al repo (con pruebas, colección de Postman, commits sugeridos y una nota de lo verificado y lo no verificado), y avísame si algo del plan choca con lo que pido.

## 2. Estado actual

| Paso | Alcance | Estado |
|---|---|---|
| 0 | Fundación: kernel compartido, `X-Request-Id`, errores `problem+json`, ArchUnit, configuración | **Hecho y en el repositorio** |
| 1 | Autenticación: registro, login, refresh con rotación, logout, recuperación y cambio de contraseña, `/me`, seguridad global con JWT | **Hecho; probado con Postman** |
| 1b | JWT con **RS256** (RSA 2048) y **access tokens revocables** (ligados a la sesión) | **Hecho; verificado (pruebas en verde y Postman)** |
| 2 | Espacios, miembros e invitaciones (identity · Workspaces) | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G12 y `docs/adr/0008` |
| 3 | Cuentas, estados de tarjeta y categorías (ledger A) | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G13 y `docs/adr/0009` |
| 4 | Movimientos, tipos de cambio y saldos (ledger B) | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G14 y `docs/adr/0010` |
| 5 | Reportes del Resumen y la Semana (reports A) | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G15 y `docs/adr/0011` |
| 6 | Gastos recurrentes y su job diario | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G16 y `docs/adr/0012` |
| 7 | Compras en cuotas | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G17 y `docs/adr/0013` |
| 8 | Proyectos, áreas, trabajos y pagos | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G18 y `docs/adr/0014` |
| 9A | Metas de ahorro: ficha, lugares, rubros, aportes y resumen | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G19 y `docs/adr/0015` |
| 9B | Metas de ahorro: avance, simulador, opciones por plazo, foto y borrado de aportes de seguimiento | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G20 y `docs/adr/0016` |
| 10 | Reportes completos y exportación (reports B); quitar la foto de una meta | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G21 y `docs/adr/0017` |
| 11 | Presupuestos e importación CSV o Excel; restaurar movimientos | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G22 y `docs/adr/0018` |
| 12 | Auditoría | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G23 y `docs/adr/0019` |
| 13 | Cierre del backend: endurecimiento y operación | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G24 y `docs/adr/0020` |
| 14 | Envío real de correos (Gmail para probar; Resend con dominio propio) | **Hecho; probado con Mailpit**. Detalle en `03-BACK.md` G25 y `docs/adr/0021` |
| 15 | Correcciones de la revisión de seguridad | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G26 y `docs/adr/0022` |
| 16 | Confirmar el correo al registrarse | **Hecho; probado con Postman y Mailpit**. Detalle en `03-BACK.md` G27 y `docs/adr/0023` |
| 17 | Correcciones de la segunda revisión | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G28 y `docs/adr/0024` |
| 18 | Margen al renovar la sesión y contrato detallado | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G29 y `docs/adr/0025` |
| 19 | Cambiar la contraseña quita el bloqueo de inicio de sesión | **Hecho**. Detalle en `03-BACK.md` G30 y `docs/adr/0024` |
| 20 | Reactivar cuentas y categorías, y borrar una cuenta con sus movimientos | **Hecho**. Detalle en `03-BACK.md` G31 y `docs/adr/0026` |
| 21 | Tipos de cuenta propios, y el mismo nombre con otro tipo o moneda | **Hecho**. Detalle en `03-BACK.md` G32 y `docs/adr/0027` |
| 22 | Corregir el tipo de cambio de un día, y espacios sin categorías iniciales | **Hecho**. Detalle en `03-BACK.md` G33 y `docs/adr/0028` y `0029` |
| 23 | Registrar un recurrente antes de su día | **Hecho**. Detalle en `03-BACK.md` G34 y `docs/adr/0030` |
| 24 | El presupuesto del proyecto es el total que puso la persona | **Hecho**. Detalle en `03-BACK.md` G35 y `docs/adr/0031` |
| 25 | El monto de una meta es el que puso la persona | **Hecho**. Detalle en `03-BACK.md` G36 y `docs/adr/0032` |
| 26 | Cambiar mi nombre, y un historial que dice de cuál se trata | **Hecho**. Detalle en `03-BACK.md` G37 y `docs/adr/0033` |
| 27 | Eliminar mi cuenta o un espacio, con 14 días para arrepentirse, y cuentas sin espacio por defecto | **Hecho**. Detalle en `03-BACK.md` G38 y `docs/adr/0034` a `0037` |
| 28 | Copia de seguridad: descargar un espacio y volver a cargarlo | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G39 y `docs/adr/0038` y `0039` |
| 29 | Color de la app en la cuenta, y crear la base a mano | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G40 y `docs/adr/0040` y `0041` |
| 30 | Mensajes y correos en inglés, y el idioma en la cuenta | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G41 y `docs/adr/0042` |
| 31 | Límites de uso, correcciones de la revisión y perfil de producción | **Hecho; probado con Postman**. Detalle en `03-BACK.md` G42, `docs/adr/0043` y `07-DESPLIEGUE.md` |
| 32 | Prueba piloto en Docker: web, API y base, como publicadas | **Hecho**. Detalle en `03-BACK.md` G43, `docs/adr/0044` y `piloto/README.md` |
| 33 | Correcciones de la revisión final: correo confirmado para los archivos, límites que se recuerdan y fijos al despertar | **Hecho**. Detalle en `docs/adr/0045` |
| 34 | Fijos semanales y tarjeta en dos monedas. En la web, el paso F11 | **Hecho**. Detalle en `docs/adr/0046` |
| 35 | Al editar un fijo, sus movimientos por confirmar cambian con él | **Hecho; probado con Postman**. Detalle en `docs/adr/0047` |

Endpoints del contrato: **131** (dos agregados en el paso 9B, uno en el 10, cuatro en el 13, dos en el 16, tres en el 20, cuatro en el 21, uno en el 22, uno en el 23, uno en el 26, dos en el 27, tres en el 28, uno en el 29 y uno en el 30); **todos implementados**.

**Qué se verificó y cómo.** Hasta el paso 4 los entregables se prepararon en un entorno sin acceso a Maven Central y Spring, R2DBC y seguridad se validaban al ejecutarlos tú. Desde el paso 5 se trabaja directamente en el repositorio: `./gradlew test`, los repositorios contra PostgreSQL real (Testcontainers) y las colecciones de Postman (`postman/run-postman.sh`) se ejecutan antes de entregar. Cada paso se entrega ya marcado «Hecho», para que el estado entre en su mismo commit; si al probarlo encuentras un fallo, se corrige antes de subirlo.

**Decisiones vigentes (no se reabren sin motivo):**

- Monolito modular con **arquitectura hexagonal** por módulo (`api`, `domain`, `application`, `adapter`); reglas verificadas con ArchUnit. Módulos: `identity`, `ledger`, `recurring`, `installments`, `projects`, `savings`, `reports`, `imports`, `budgets`, `audit` (más `shared` y `bootstrap`).
- Stack: Java 25, Spring Boot 4.2, WebFlux, R2DBC, PostgreSQL 17, Gradle; Swagger UI con springdoc; **contrato primero** (`openapi.yaml` manda).
- Un solo registro de dinero: **el movimiento**. Pagos de proyecto, aportes y cuotas son movimientos; se ven en Semana, Resumen y Reportes sin duplicarse.
- Espacios (workspaces) independientes por persona, con roles `OWNER`, `EDITOR`, `VIEWER`; **sin administrador global**. Cabecera `X-Workspace-Id` en los endpoints de negocio.
- Moneda base y zona horaria por espacio; cada movimiento guarda su tipo de cambio y el equivalente en moneda base. Criterio de tarjetas configurable (`ON_PAYMENT` por defecto).
- Detalle siempre opcional: un proyecto o una meta nace con solo el nombre.
- Seguridad: JWT **RS256** de 15 minutos ligado a una sesión revocable; refresh token opaco con rotación y detección de reutilización; tokens de invitación y recuperación **siempre en el cuerpo**; autenticación **global** (solo 7 rutas públicas).
- Trazabilidad: `X-Request-Id` en toda petición, en errores (`requestId`), en todos los logs y en `audit_log.request_id`; errores `application/problem+json` con `code` estable (catálogo de 46 códigos en `02-API.md`).
- Movimientos: el dinero solo se escribe por ledger (`LedgerFacade`); idempotencia por `Idempotency-Key`; foto del tipo de cambio al registrar; cursor por claves `(fecha, creación, id)`; saldos en una consulta SQL; `TransactionPostedEvent` tras confirmar la transacción (ADR 0010).
- Reportes: `reports` solo lee, con SQL directo; semanas completas aunque crucen de mes; el criterio de tarjetas se aplica en la consulta (ADR 0011).
- Recurrentes: cada regla genera un movimiento por mes a través de `LedgerFacade`, con una clave de idempotencia por regla y mes; sin bloqueos; a nombre del dueño del espacio (ADR 0012).
- Cuotas: a la tarjeta va el capital y el interés es un egreso aparte; la cuota y sus movimientos se guardan juntos; borrar el pago reabre la cuota (ADR 0013).
- Proyectos: el pago es el movimiento; `ledger` pregunta a `projects` antes de vincular (ADR 0014).
- Metas: el aporte se guarda aparte y, si es real, sigue a su transferencia cuando se corrige o se borra (ADR 0015).
- Cuentas y categorías: borrar = archivar si hay movimientos; otros módulos impiden borrar una cuenta implementando `AccountUsageContributor`; un nivel de subcategorías; sin categorías iniciales desde el paso 22 (ADR 0029); antes, por evento, arranque y red de seguridad al listar (ADR 0009).
- Permisos: los endpoints de negocio toman el espacio de `X-Workspace-Id` (filtro que comprueba la membresía y entrega un `WorkspaceAccess` con `@CurrentWorkspace`); los de `/workspaces/{id}/…` lo comprueban en el caso de uso. `RoleGuard`/`WorkspaceRole` están en `identity.api`. `WorkspaceCreatedEvent` se publica después de confirmar la transacción.
- Base de datos creada con el script manual `db/finanzas-schema.sql`; sus secciones `V1…V9` serán las migraciones; Flyway se adopta en el paso 13 con `baseline-version: 9`.

## 3. Reglas de trabajo (valen para todos los pasos)

**Cómo se entrega un paso:** los cambios quedan hechos en la carpeta del repositorio, sin commit; un `PASO-N-LEEME.md` en la raíz (solo local, ignorado por git) con qué trae, cómo probarlo y los commits sugeridos; una colección de Postman con pruebas automáticas; y la documentación actualizada.

**Definición de terminado:**

- Las reglas de negocio viven en el **dominio** (Java puro) con pruebas unitarias.
- Cada caso de uso se prueba con **repositorios en memoria** (fakes) sin Spring ni base de datos.
- Los repositorios R2DBC se prueban contra PostgreSQL real (Testcontainers) desde el paso 3.
- Los controladores son fieles al contrato: mismas rutas, campos, estados HTTP y **códigos de error del catálogo**.
- `./gradlew test` en verde, incluido `ArchitectureTest`.
- Los logs de cada caso de uso llevan el `requestId`; nada sensible en los logs (contraseñas, tokens, `Authorization`, cuerpos completos; correos enmascarados con `Masks.email`).
- Colección de Postman del paso, `03-BACK.md` actualizado y commits convencionales en una rama `feat/paso-N-…`.

**Convenciones que ya existen en el código:**

| Tema | Convención |
|---|---|
| Excepciones de dominio → HTTP | `ValidationException` 400 · `UnauthorizedException` 401 · `ForbiddenException` 403 · `NotFoundException` 404 · `ConflictException` 409 · `BusinessRuleException` 422 · `TooManyRequestsException` 429 · cualquier otra 500. Se traducen en `GlobalExceptionHandler` (con `code` y `requestId`) |
| Kernel compartido | `Money` (BigDecimal + moneda; `splitInto` reparte y la última absorbe el resto), `WorkspaceId`, `UserId`, `DateRange`, `DomainEvent`, `Masks` |
| Transacciones | Puerto `TransactionRunner.inTransaction(Mono)`; un caso de uso = una transacción |
| Tiempo | Siempre un `Clock` inyectado; «hoy» y los límites de día, semana y mes salen de la zona horaria del espacio |
| Persistencia | `DatabaseClient` con SQL explícito dentro de `adapter/out/persistence`; todas las consultas filtran por `workspace_id`; `bindNull` para nulos; `OffsetDateTime` para `timestamptz` |
| Pruebas | Dominio y casos de uso con fakes en `src/test/.../support`; `Expect.thrown(Tipo.class, () -> …)` para inspeccionar errores; relojes controlables con `TestClock` |
| Paquetes | `com.finanzas.<módulo>.{api, domain, application.{port.in, port.out, service}, adapter.{in.web, out.persistence, …}}` |
| Comunicación entre módulos | Solo por el paquete `api` del otro módulo o por eventos; **`ledger` no depende de ningún otro módulo de negocio** |
| Postman | Una colección por paso en `postman/`, con pruebas (`pm.test`) y variables de colección |

**Decisiones de diseño tempranas que ahorran rehacer** (están en los pasos donde aplican): el publicador de eventos adjunta `requestId`, `userId` y `workspaceId` (paso 4); `AccountUsageContributor` en `ledger.api` para el borrado de cuentas (paso 3); `LedgerFacade` en `ledger.api` para que otros módulos creen movimientos (paso 4); `WorkspaceCreatedEvent` para las categorías iniciales (pasos 2 y 3).

## 4. Dependencias entre pasos

```
0 ─► 1 ─► 1b ─► 2 ─► 3 ─► 4 ─┬─► 5 ──────────────┐
                              ├─► 6 ──┐            │
                              ├─► 7 ──┼─► 10 ──────┤
                              ├─► 8   │            ├─► 13 (cierre)
                              ├─► 9   │            │
                              ├─► 11  │            │
                              └─► 12 ◄┘ (pasos 3 a 9) ┘
```

Después del paso 4 los pasos 5 a 9 y 11 son independientes entre sí: se pueden reordenar según lo que necesite la pantalla que quieras ver primero. El 10 necesita 5, 6 y 7; el 12, los eventos de los demás.

## 5. Pasos del backend

| Paso | Módulo | Endpoints | Depende de |
|---|---|---|---|
| 2 | identity | 14 | Paso 1 |
| 3 | ledger | 11 | Paso 2 |
| 4 | ledger | 9 | Paso 3 |
| 5 | reports | 2 | Paso 4 |
| 6 | recurring | 4 | Paso 4 |
| 7 | installments | 5 | Paso 4 |
| 8 | projects | 14 | Paso 4 |
| 9 | savings | 21 | Paso 4 |
| 10 | reports | 5 | Pasos 5, 6, 7 |
| 11 | budgets / imports | 7 | Paso 4 |
| 12 | audit | 1 | Pasos 3 a 9 |
| 13 | transversal | 0 | Pasos 1 a 12 |

### Paso 2: Espacios, miembros e invitaciones (identity · Workspaces)

**Depende de:** Paso 1.  **Tablas:** `workspaces`, `memberships` (un dueño por espacio), `invitations`, `users`.

**Objetivo.** Que una persona pueda tener varios espacios, invitar a otras con un rol y que **todos los endpoints de negocio queden protegidos por espacio y por rol**. Es la base de los pasos 3 en adelante.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/workspaces` | Mis espacios | sesión |
| POST | `/workspaces` | Crear espacio nuevo (quedas como dueño) | sesión |
| GET | `/workspaces/{workspaceId}` | Detalle del espacio | VIEWER |
| PUT | `/workspaces/{workspaceId}/settings` | Moneda base, zona horaria, semana, criterio de tarjetas y módulos | OWNER |
| GET | `/workspaces/{workspaceId}/members` | Miembros y roles | VIEWER |
| PUT | `/workspaces/{workspaceId}/members/{userId}/role` | Cambiar rol de un miembro | OWNER |
| DELETE | `/workspaces/{workspaceId}/members/{userId}` | Quitar a un miembro | OWNER |
| GET | `/workspaces/{workspaceId}/invitations` | Invitaciones pendientes | OWNER |
| POST | `/workspaces/{workspaceId}/invitations` | Invitar a alguien (devuelve el enlace para correo, WhatsApp o copiar) | OWNER |
| DELETE | `/workspaces/{workspaceId}/invitations/{invitationId}` | Revocar una invitación | OWNER |
| POST | `/invitations/preview` | Ver una invitación con su token (para mostrarla antes de iniciar sesión) | público |
| POST | `/invitations/accept` | Aceptar una invitación (requiere sesión; si no hay cuenta se crea primero) | sesión |
| POST | `/invitations/decline` | Rechazar una invitación | público |
| GET | `/me/invitations` | Invitaciones pendientes para mi correo | sesión |

**Códigos de error de negocio de este paso:** `ALREADY_MEMBER`, `CANNOT_CHANGE_OWNER`, `CANNOT_REMOVE_OWNER`, `INVITATION_EMAIL_MISMATCH`, `INVITATION_PENDING`, `MEMBER_NOT_FOUND`, `NOT_A_MEMBER`, `ROLE_INSUFFICIENT`, `TOKEN_INVALID_OR_EXPIRED`, `VALIDATION_ERROR`.

**Reglas y decisiones:**

- **Filtro del espacio activo** (`WorkspaceResolverFilter`, WebFilter que corre después de la seguridad): lee `X-Workspace-Id`, comprueba la membresía del usuario autenticado y deja un `WorkspaceAccess(workspaceId, userId, role)` en el `exchange` y en el contexto de Reactor. Sin cabecera: 400 `WORKSPACE_HEADER_REQUIRED`; sin membresía: 403 `NOT_A_MEMBER`. Rellena también los atributos `userId` y `workspaceId` del log de acceso. No se aplica a `/workspaces/**`, `/me`, `/me/invitations`, `/invitations/**` ni `/auth/**`
- **Guardia de roles**: cada caso de uso exige un rol mínimo (`VIEWER` lee, `EDITOR` escribe, `OWNER` administra) con una pieza reutilizable (`RoleGuard.require(access, Role.EDITOR)`) → 403 `ROLE_INSUFFICIENT`. El contrato declara el mínimo de cada operación en `x-required-role`
- Crear espacio: quien lo crea queda `OWNER`; moneda y zona válidas; se publica `WorkspaceCreatedEvent` (en `identity.api`) para que `ledger` cree las categorías iniciales en el paso 3
- `updateSettings` solo cambia los campos enviados; cambiar la moneda base **no recalcula** equivalentes ya guardados; cambiar el criterio de tarjetas solo afecta reportes
- Roles: no se puede cambiar ni quitar al dueño (422 `CANNOT_CHANGE_OWNER`, `CANNOT_REMOVE_OWNER`); solo se asigna `EDITOR` o `VIEWER`
- Invitación: token opaco de 256 bits (`OpaqueTokens`), guardado como hash, vence a los 7 días; el enlace es `{frontend}/invitations#token=…` y se devuelve **solo al crear**; si el correo ya es miembro, 409 `ALREADY_MEMBER`; si hay una pendiente para ese correo, 409 `INVITATION_PENDING`
- `preview` y `decline` son públicos y reciben el token **en el cuerpo**; token inexistente, vencido, usado o revocado responde siempre 404 `TOKEN_INVALID_OR_EXPIRED`
- `accept` exige sesión **con el mismo correo** de la invitación (403 `INVITATION_EMAIL_MISMATCH`); crea la membresía y marca la invitación aceptada en una transacción; la clave primaria `(user_id, workspace_id)` evita duplicados
- Los correos salen por `SendEmailPort` (ya existe el adaptador de log y el SMTP)

**Piezas a crear:**

- `identity.api`: `WorkspaceCreatedEvent`, `WorkspaceAccess` (para que otros módulos lean el espacio activo sin conocer el dominio)
- `shared.web`: `WorkspaceResolverFilter`, argumento de controlador `@CurrentWorkspace` que entrega el `WorkspaceAccess`; `shared.domain`: `RoleGuard`
- Dominio: `Invitation`, `Member`; ampliar `Workspace` con `withSettings`
- Puertos de entrada: `CreateWorkspaceUseCase`, `UpdateWorkspaceSettingsUseCase`, `ListWorkspacesQuery`, `ManageMembersUseCase`, `InviteMemberUseCase`, `PreviewInvitationQuery`, `AcceptInvitationUseCase`, `DeclineInvitationUseCase`, `ListMyInvitationsQuery`
- Puertos de salida: `InvitationRepository`, `MembershipRepository` (ampliar: listar, cambiar rol, quitar, buscar por usuario y espacio), `WorkspaceRepository` (ampliar: leer y actualizar)
- Adaptadores: `WorkspaceController`, `InvitationController`, repositorios R2DBC

**Trampas a evitar:**

- El filtro debe ejecutarse **después** de Spring Security (necesita el usuario) y **antes** de los controladores; verifica el `@Order` con una prueba
- Cada consulta de los pasos siguientes recibe el `WorkspaceId` del `WorkspaceAccess`, **nunca** de un parámetro del cliente
- No devuelvas `link` fuera de `createInvitation`; en la base solo existe el hash
- Un usuario puede pertenecer a muchos espacios: `GET /workspaces` une `memberships` con `workspaces` y trae el rol de cada uno
- Prueba el aislamiento: un usuario del espacio A que envía el `X-Workspace-Id` del B recibe 403

**Pruebas a escribir:**

- Dominio y casos de uso con fakes (invitar, aceptar con otro correo, aceptar dos veces, vencida, revocada)
- `WorkspaceResolverFilterTest` con `MockServerWebExchange` (sin cabecera, sin membresía, con rol)
- Prueba de aislamiento entre espacios

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Crear un segundo espacio y verlo en `GET /workspaces` con rol `OWNER`
- Invitar a un correo, copiar el `link`, previsualizar, aceptar con otro usuario y ver el espacio con su rol
- Con ese usuario `VIEWER`, un `PUT` de ajustes responde 403 `ROLE_INSUFFICIENT`

**Commit sugerido:** `feat(identity): espacios, roles, invitaciones y filtro de X-Workspace-Id`

### Paso 3: Cuentas, estados de tarjeta y categorías (ledger A)

**Depende de:** Paso 2.  **Tablas:** `accounts`, `card_statements`, `categories`.

**Objetivo.** Las cuentas (de nombre libre) y las categorías del espacio, con sus categorías iniciales. Primer módulo de negocio y primer uso del filtro de espacio y de los roles.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/accounts` | Listar cuentas | VIEWER |
| POST | `/accounts` | Crear cuenta (nombre libre) | EDITOR |
| GET | `/accounts/{accountId}` | Detalle | VIEWER |
| PUT | `/accounts/{accountId}` | Editar | EDITOR |
| DELETE | `/accounts/{accountId}` | Archivar o borrar (borrado lógico) | EDITOR |
| GET | `/accounts/{accountId}/statements` | Estados de cuenta de una tarjeta | VIEWER |
| PUT | `/accounts/{accountId}/statements/{period}` | Fechas reales de corte y pago de un mes | EDITOR |
| GET | `/categories` | Listar | VIEWER |
| POST | `/categories` | Crear | EDITOR |
| PUT | `/categories/{categoryId}` | Editar | EDITOR |
| DELETE | `/categories/{categoryId}` | Borrar (lógico) | EDITOR |

**Códigos de error de negocio de este paso:** `ACCOUNT_HAS_TRANSACTIONS`, `ACCOUNT_IN_USE`, `ACCOUNT_NAME_TAKEN`, `CARD_FIELDS_NOT_ALLOWED`, `CATEGORY_KIND_MISMATCH`, `CATEGORY_NAME_TAKEN`, `NOT_A_CREDIT_CARD`.

**Reglas y decisiones:**

- Cuenta: nombre único por espacio sin distinguir mayúsculas y hasta 80 caracteres (422 `ACCOUNT_NAME_TAKEN`); `closingDay`, `dueDay` y `creditLimit` solo en `CREDIT_CARD` (422 `CARD_FIELDS_NOT_ALLOWED`); `openingBalance` por defecto 0
- No se puede cambiar la moneda ni el tipo de una cuenta con movimientos (422 `ACCOUNT_HAS_TRANSACTIONS`)
- Borrar: borrado lógico solo si **no** la usan reglas recurrentes, planes de cuotas ni metas activos (409 `ACCOUNT_IN_USE`). Como esos módulos aún no existen y `ledger` no puede depender de ellos, define en `ledger.api` la interfaz `AccountUsageContributor`; cada módulo posterior la implementa y `ledger` inyecta la lista de todos
- Estados de cuenta: `period` en la ruta `YYYY-MM`; si no hay estado se usan los días por defecto de la cuenta; solo para tarjetas (422 `NOT_A_CREDIT_CARD`); `PUT` es idempotente por mes
- Categorías: nombre único por tipo y padre (422 `CATEGORY_NAME_TAKEN`); la subcategoría debe ser del mismo tipo que el padre (422 `CATEGORY_KIND_MISMATCH`); si tiene movimientos se archiva en vez de desaparecer
- **Categorías iniciales** (propuesta): egresos Comida, Servicios, Transporte, Salud, Hogar, Compras, Educación, Diezmo y donaciones, Ocio, **Proyectos**, **Intereses y comisiones**, Otros; ingresos Sueldo, Negocio, Devoluciones, Otros ingresos. «Proyectos» e «Intereses y comisiones» las usan los pasos 7 y 8
- Las categorías iniciales se crean escuchando `WorkspaceCreatedEvent` (idempotente) y, para los espacios que ya existen, con un `ApplicationRunner` de arranque que rellena los que no tengan

**Piezas a crear:**

- `ledger.api`: `AccountUsageContributor`, `LedgerFacade` (se llenará en el paso 4)
- Dominio: `Account`, `AccountType`, `Category`, `CategoryKind`, `CardStatement`, `StatementPeriod`
- Puertos de salida: `AccountRepository`, `CategoryRepository`, `CardStatementRepository`, `AccountUsagePort` (¿tiene movimientos?)
- Adaptadores: `AccountController`, `CategoryController` (un controlador por recurso), repositorios R2DBC, `DefaultCategoriesSeeder`

**Trampas a evitar:**

- Toda inserción lleva `workspace_id`: las claves foráneas compuestas rechazan mezclar espacios
- Los índices únicos son parciales (`deleted_at IS NULL`): verifica antes de insertar y traduce `DuplicateKeyException` al código de negocio
- `char(3)` de la moneda: valida el código ISO con `Currency.getInstance`
- El ejemplo guiado de `03-BACK.md` (G5) es justamente `createAccount`

**Pruebas a escribir:**

- Dominio de `Account` y reglas de tarjeta
- Casos de uso con fakes
- Repositorios contra PostgreSQL real con Testcontainers (agregar la dependencia en este paso)

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Crear «Mi efectivo» y una tarjeta con corte 20 y pago 15; repetir el nombre en mayúsculas da 422
- `GET /categories` devuelve las categorías iniciales en un espacio nuevo y en uno ya existente
- Un `VIEWER` no puede crear cuentas (403)

**Commit sugerido:** `feat(ledger): cuentas, estados de tarjeta y categorías con categorías iniciales`

### Paso 4: Movimientos, tipos de cambio y saldos (ledger B)

**Depende de:** Paso 3.  **Tablas:** `transactions`, `exchange_rates` (y lectura de `accounts`, `categories`).

**Objetivo.** El núcleo del dinero: ingresos, egresos y transferencias con idempotencia, multi-moneda, paginación por cursor y saldos por cuenta.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/transactions` | Listar con filtros y paginación por cursor | VIEWER |
| POST | `/transactions` | Registrar movimiento | EDITOR |
| GET | `/transactions/{transactionId}` | Detalle | VIEWER |
| PUT | `/transactions/{transactionId}` | Editar | EDITOR |
| DELETE | `/transactions/{transactionId}` | Eliminar (va a la papelera) | EDITOR |
| POST | `/transactions/{transactionId}/confirm` | Confirmar un movimiento pendiente (PLANNED a POSTED) | EDITOR |
| GET | `/exchange-rates` | Tipos de cambio usados | VIEWER |
| POST | `/exchange-rates` | Guardar un tipo de cambio | EDITOR |
| GET | `/accounts/balances` | Saldo de cada cuenta y total en moneda base | VIEWER |

**Códigos de error de negocio de este paso:** `AMOUNT_MUST_BE_POSITIVE`, `CATEGORY_KIND_MISMATCH`, `EXCHANGE_RATE_REQUIRED`, `IDEMPOTENCY_KEY_REUSED`, `INVALID_RANGE`, `RATE_ALREADY_EXISTS`, `TO_AMOUNT_REQUIRED`, `TRANSACTION_NOT_PLANNED`, `TRANSFER_SAME_ACCOUNT`.

**Reglas y decisiones:**

- **Formas válidas** (también las impone la base con `ck_tx_shape`): INCOME/EXPENSE exigen categoría del mismo tipo y no llevan `toAccountId`; TRANSFER exige `toAccountId` distinto de `accountId` y no lleva categoría; monto > 0; `projectItemId` exige `projectId`
- Transferencia entre monedas distintas exige `toAmount` (422 `TO_AMOUNT_REQUIRED`)
- **Moneda base**: si la cuenta no está en la moneda base del espacio se guarda `exchangeRate` (el enviado o el último guardado para el par en esa fecha o antes; si no hay, 422 `EXCHANGE_RATE_REQUIRED`) y `amountBase = amount × exchangeRate` redondeado a la moneda base (HALF_UP). Para leer la moneda base, `ledger` usa una interfaz de `identity.api` (no su dominio)
- **Idempotencia**: la cabecera `Idempotency-Key` se guarda en `transactions.idempotency_key` (único por espacio) y el hash del cuerpo en `metadata` (`idemHash`). Misma clave y mismo hash: devuelve el movimiento original; mismo `key` con otro cuerpo: 409 `IDEMPOTENCY_KEY_REUSED`. En una carrera, captura `DuplicateKeyException` y vuelve a leer
- `PLANNED` no afecta saldos; `confirm` lo pasa a `POSTED` (422 `TRANSACTION_NOT_PLANNED` si ya lo está); borrar es lógico
- **Listado con cursor (keyset)**: orden `date desc, created_at desc, id desc`; el cursor es un Base64 URL de `{date, createdAt, id}` y la página siguiente usa la comparación de tuplas `(date, created_at, id) < (:d, :c, :i)`; `limit` por defecto 50, máximo 200; devuelve `nextCursor` solo si hay más. Filtros: `from`, `to`, `accountId`, `categoryId`, `projectId`, `type`, `status`
- **Saldos**: `opening_balance` + ingresos − egresos ± transferencias (en la cuenta destino suma `to_amount`, o `amount` si es la misma moneda), solo `POSTED` y no borrados; en tarjetas el saldo es negativo y `debt` es su valor positivo; `balanceBase` con el último tipo de cambio del par (vacío si no hay)
- Publicar `TransactionPostedEvent` (en `ledger.api`) al registrar o confirmar; **el publicador de eventos debe adjuntar `requestId`, `userId` y `workspaceId`** leyéndolos del contexto de Reactor, para que `audit` (paso 12) los use sin cambiar nada
- `LedgerFacade` (en `ledger.api`): `registerTransaction`, `registerTransfer` y `registerExpense` para que `projects`, `savings`, `installments` y `recurring` creen movimientos sin tocar el dominio de `ledger`

**Piezas a crear:**

- Dominio: `Transaction` (fábricas `income`, `expense`, `transfer` que validan las invariantes), `TransactionType`, `TransactionStatus`, `ExchangeRate`, `TransactionCursor`
- Puertos de entrada: `RegisterTransactionUseCase`, `UpdateTransactionUseCase`, `DeleteTransactionUseCase`, `ConfirmTransactionUseCase`, `ListTransactionsQuery`, `GetAccountBalancesQuery`, `ManageExchangeRatesUseCase`
- Puertos de salida: `TransactionRepository`, `ExchangeRateRepository`, `BalanceQueryPort`, `WorkspaceSettingsPort` (adaptador sobre `identity.api`)
- Adaptadores: `TransactionController`, `ExchangeRateController`, `AccountController.balances`, `R2dbcTransactionRepository`, `R2dbcBalanceQuery` (SQL de agregación)

**Trampas a evitar:**

- Dinero siempre `Money`/`BigDecimal`; el redondeo vive en un solo lugar
- El cursor es opaco: no lo documentes como formato estable y valida que no esté manipulado (si no decodifica, 400)
- Un `UPDATE` no debe saltarse las invariantes: reconstruye el agregado con la fábrica y vuelve a validar
- Las fechas son `date` en el calendario del espacio: «hoy» sale del `Clock` y la zona del espacio
- Al enlazar a `projectId`/`projectItemId` la base ya verifica que sean del mismo espacio

**Pruebas a escribir:**

- Dominio de `Transaction` (todas las invariantes y los redondeos)
- Casos de uso con fakes, incluida la idempotencia
- Repositorio y saldos con Testcontainers: casos con transferencias entre monedas, tarjetas y movimientos `PLANNED`
- Paginación: 5 movimientos con `limit=2` recorren 3 páginas sin repetir ni omitir

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Registrar un egreso de 36 y ver el saldo bajar; repetir con la misma `Idempotency-Key` no duplica
- Cuenta en USD con espacio en PEN: sin `exchangeRate` usa el último guardado y calcula `amountBase`
- `limit=2` + `nextCursor` recorre todo el listado

**Commit sugerido:** `feat(ledger): movimientos con idempotencia, multi-moneda, cursor y saldos`

### Paso 5: Reportes del Resumen y la Semana (reports A)

**Depende de:** Paso 4.  **Tablas:** Lectura de `transactions`, `accounts`, `categories`, `workspaces`.

**Objetivo.** Los datos de las pantallas Resumen y Semana, respetando el criterio de tarjetas del espacio. Primer módulo de solo lectura (CQRS ligero: SQL directo, sin dominio rico).

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/reports/weekly` | Vista semanal | VIEWER |
| GET | `/reports/monthly` | Ingresos vs egresos por mes | VIEWER |

**Códigos de error de negocio de este paso:** `INVALID_RANGE`.

**Reglas y decisiones:**

- **Criterio de tarjetas**. `ON_PAYMENT` (por defecto): los egresos del reporte son los egresos de cuentas que **no** son tarjeta **más** las transferencias hacia cuentas `CREDIT_CARD`; las compras con tarjeta aparecen en el detalle por día pero **no suman**. `ON_PURCHASE`: suman los egresos incluidas las tarjetas y las transferencias hacia tarjetas **no** suman. En ambos modos las demás transferencias entre cuentas propias no cuentan
- El detalle de cada caso está en la tabla del final de este paso
- Solo movimientos `POSTED` y no borrados; usa `amount_base` si existe, si no `amount` (la cuenta ya está en la moneda base)
- Semana: empieza según `week_starts_on` del espacio (para domingo, `date_trunc('week', date + 1) - 1 día`); el mes se pide como `YYYY-MM`
- Mensual: ingresos, egresos, neto y `savingsRate = neto / ingresos` (vacío si no hay ingresos), más los promedios del rango; `accountId` limita a una cuenta; `to` no puede ser anterior a `from` (422 `INVALID_RANGE`)
- Todos los reportes deben exigir como mínimo rol `VIEWER`

**Piezas a crear:**

- Puertos de entrada: `GetWeeklyReportQuery`, `GetMonthlyReportQuery`; puerto de salida `ReportQueryPort`
- Adaptador `R2dbcReportQuery` (SQL) y `ReportController`; objetos de lectura en `adapter.in.web.dto`
- Sin dominio rico: el módulo no tiene `domain`

**Trampas a evitar:**

- Escribe primero el SQL de cada reporte y pruébalo con datos de ejemplo en PostgreSQL; después envuélvelo
- Revisa con `EXPLAIN` que usa los índices `ix_tx_ws_date` y similares
- Los totales deben coincidir con los de `GET /transactions` filtrado igual

**Pruebas a escribir:**

- Testcontainers con un conjunto de datos fijo que cubra ambos criterios de tarjeta y la semana que empieza en domingo
- Comparación del total semanal con la suma del detalle diario

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Con compras con tarjeta, cambiar `cardAccountingMode` en Ajustes cambia los totales del reporte pero no los datos
- Los totales de la semana coinciden con los de las pantallas Semana y Resumen

**Criterio de tarjetas, caso por caso.** Es la referencia para todos los reportes (los del paso 5 y los del 10). «Al pagar» cuenta el dinero que entra o sale de las cuentas que **no** son tarjeta; «al comprar» cuenta los ingresos y egresos de todas las cuentas y ninguna transferencia.

| Qué pasó | Cómo se registra | Al pagar (`ON_PAYMENT`) | Al comprar (`ON_PURCHASE`) |
|---|---|---|---|
| Sueldo que llega al banco | Ingreso en el banco | Ingreso | Ingreso |
| Compra con efectivo o débito | Egreso en esa cuenta | Egreso | Egreso |
| Compra con la tarjeta de crédito | Egreso en la tarjeta | No suma; se ve en su día | Egreso, el día de la compra |
| Interés o comisión que cobra la tarjeta | Egreso en la tarjeta | No suma hasta que lo pagas | Egreso, el día del cargo |
| Pago de la tarjeta, total o parcial | Transferencia del banco a la tarjeta | Egreso por lo pagado, el día del pago | No suma |
| Devolución de una compra en la tarjeta | Ingreso en la tarjeta | No suma: baja lo que pagarás después | Ingreso |
| Traspaso de deuda entre dos tarjetas | Transferencia de tarjeta a tarjeta | No suma: cuenta al pagar la segunda | No suma |
| Ahorro o traspaso entre cuentas propias | Transferencia | No suma | No suma |
| Retiro de efectivo con la tarjeta | Transferencia de la tarjeta a otra cuenta | No suma (ver la nota) | No suma |
| Cualquier pendiente (`PLANNED`) | — | No suma | No suma |

- **Ejemplo.** El 4 de noviembre compras 400 con la tarjeta y el 10 pagas 300. Al pagar, noviembre tiene 300 de egreso y los 100 restantes contarán el mes en que los pagues. Al comprar, noviembre tiene 400 y el pago no suma.
- **Cambiar de criterio** solo cambia cómo se suman los reportes, también los de meses pasados. No modifica movimientos ni saldos.
- **Nota, retiro de efectivo con la tarjeta.** Con «al pagar», si retiras 200, los gastas en efectivo y luego pagas la tarjeta, salen 400 de egreso (el gasto y el pago) cuando gastaste 200. Para evitarlo, registra el gasto como compra con la tarjeta, sin pasar por la cuenta Efectivo.

**Commit sugerido:** `feat(reports): reporte semanal y mensual con criterio de tarjetas`

### Paso 6: Gastos recurrentes y su job diario

**Depende de:** Paso 4.  **Tablas:** `recurring_rules` y escritura en `transactions` vía `LedgerFacade`.

**Objetivo.** Reglas que generan un movimiento cada mes (gimnasio, luz, sueldo) sin duplicarse.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/recurring-rules` | Listar | VIEWER |
| POST | `/recurring-rules` | Crear | EDITOR |
| PUT | `/recurring-rules/{ruleId}` | Editar | EDITOR |
| DELETE | `/recurring-rules/{ruleId}` | Borrar | EDITOR |
| POST | `/recurring-rules/{ruleId}/register` | Registrar la próxima vez con su fecha y monto reales (paso 23) | EDITOR |

**Códigos de error de negocio de este paso:** `VALIDATION_ERROR`, `AMOUNT_MUST_BE_POSITIVE`, `CATEGORY_KIND_MISMATCH`; y `ACCOUNT_IN_USE` al borrar la cuenta.

**Reglas y decisiones:**

- `dayOfMonth` de 1 a 31; si el mes es más corto se usa el último día; `endDate` no antes de `startDate`
- `isEstimated=true`: el movimiento nace `PLANNED` y se confirma con el monto real
- `nextRun` lo calcula el servidor (`Schedule`, dominio puro)
- **Job diario** en `adapter/in/job` (`@Scheduled`): para cada regla activa con `next_run <= hoy` (hoy según la zona de **cada espacio**) (se revisa cada minuto, configurable) crea el movimiento con la clave de idempotencia `rule:{id}:{yyyy-MM}` y avanza `next_run`. Si el servidor estuvo apagado, **se pone al día** los meses pendientes
- Con varias instancias no hace falta bloquear: la clave de idempotencia impide duplicar y el avance de `next_run` solo se guarda si nadie lo movió (ADR 0012)
- Editar una regla afecta a los movimientos futuros y a los que siguen por confirmar (paso 35); borrarla no borra los ya generados; implementa `AccountUsageContributor` (una cuenta con reglas activas no se puede borrar)

**Piezas a crear:**

- Dominio: `RecurringRule`, `Schedule`
- Puertos: `ManageRecurringRulesUseCase`, `ListRecurringRulesQuery`, `GenerateDueTransactionsUseCase`, `RecurringRuleRepository`
- Adaptadores: `RecurringRuleController`, `RecurringTransactionsJob`, repositorio R2DBC

**Trampas a evitar:**

- El job corre fuera de una petición: no hay `X-Request-Id` ni usuario; genera un `requestId` por ejecución y registra con él
- Pruébalo con un `Clock` fijo; nunca con `LocalDate.now()`
- Habilita `@EnableScheduling` en `bootstrap`

**Pruebas a escribir:**

- `Schedule` (día 31, febrero, años bisiestos, fin de regla)
- Job con fakes: ejecutarlo dos veces el mismo día no duplica; se pone al día tras días de ausencia

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Crear «Gimnasio» día 5; ejecutar el job y ver el movimiento del mes; ejecutarlo otra vez no crea otro
- Una regla estimada genera un `PLANNED` que aparece en Pendientes

**Commit sugerido:** `feat(recurring): reglas recurrentes y job diario idempotente`

### Paso 7: Compras en cuotas

**Depende de:** Paso 4.  **Tablas:** `installment_plans`, `installments`; escritura en `transactions` vía `LedgerFacade`.

**Objetivo.** Planes de cuotas sobre tarjetas, con cronograma estimado y pago del monto real.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/installment-plans` | Listar planes | VIEWER |
| POST | `/installment-plans` | Crear plan (genera el cronograma estimado) | EDITOR |
| GET | `/installment-plans/{planId}` | Detalle con cronograma | VIEWER |
| DELETE | `/installment-plans/{planId}` | Borrar plan | EDITOR |
| POST | `/installment-plans/{planId}/installments/{number}/pay` | Pagar una cuota con el monto real | EDITOR |

**Códigos de error de negocio de este paso:** `INSTALLMENT_ALREADY_PAID`, `NOT_A_CREDIT_CARD`, `PLAN_HAS_PAYMENTS`, `VALIDATION_ERROR`.

**Reglas y decisiones:**

- Cuota = capital ÷ n redondeada; **la última absorbe el resto** (`Money.splitInto`: 3,400 en 6 = 566.67 × 5 y 566.65)
- Con interés (`interestType=RATE`): cuota fija con la tasa mensual equivalente `i = (1 + TEA)^(1/12) − 1` y `cuota = P·i / (1 − (1+i)^−n)`; la última ajusta el redondeo
- Sin conocer la tasa: `estimatedInstallment` (opcional) es la cuota aproximada del banco; el interés real sale de la resta al pagar
- Vencimientos: el mismo día de cada mes desde `firstDueDate` (si el mes es corto, el último día)
- `registerPurchase=true` crea el egreso de la compra en la tarjeta con `categoryId` (422 `NOT_A_CREDIT_CARD` si la cuenta no es tarjeta)
- `payInstallment`: crea una **transferencia** desde `fromAccountId` hacia la tarjeta por el **capital** de la cuota (sin interés es el monto estimado; si se pagó menos, lo pagado) y, si `actualAmount` lo supera, un **egreso** desde la misma cuenta por la diferencia en la categoría «Intereses y comisiones»; marca la cuota `PAID` con el monto real; al pagar la última el plan pasa a `DONE`; todo en una transacción (409 `INSTALLMENT_ALREADY_PAID`)
- Deshacer un pago: borrar su movimiento devuelve la cuota a pendiente y borra también el egreso de intereses
- Tarjeta y cuenta en monedas distintas: `exchangeRate` opcional o el último guardado (422 `EXCHANGE_RATE_REQUIRED`)
- Borrar el plan solo si no tiene cuotas pagadas (409 `PLAN_HAS_PAYMENTS`); el movimiento de la compra se conserva; implementa `AccountUsageContributor`

**Piezas a crear:**

- Dominio: `InstallmentPlan`, `Installment`, `ScheduleGenerator` (con y sin interés)
- Puertos: `ManageInstallmentPlansUseCase`, `InstallmentPlansQuery`, `PayInstallmentUseCase`, `InstallmentPlanRepository`
- Adaptadores: `InstallmentPlanController`, repositorio R2DBC

**Trampas a evitar:**

- Una sola transacción de base de datos abarca la cuota y los movimientos que crea en `ledger`; usa `TransactionRunner`
- La suma del capital de las cuotas debe igualar siempre el del plan (prueba de propiedades)

**Pruebas a escribir:**

- Generador de cronograma: sin interés, con interés, 1 cuota, divisiones que no cuadran
- Pago con y sin diferencia; pago doble

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Crear 3,400 en 6 cuotas: cinco de 566.67 y una de 566.65
- Pagar la cuota 1 con 570.10 genera la transferencia y el egreso de intereses

**Commit sugerido:** `feat(installments): planes de cuotas, cronograma y pago de cuotas`

### Paso 8: Proyectos, áreas, trabajos y pagos

**Depende de:** Paso 4.  **Tablas:** `projects`, `project_areas`, `project_items`; escritura en `transactions` vía `LedgerFacade`.

**Objetivo.** Proyectos con detalle opcional (áreas, trabajos, fechas) y pagos que son el mismo movimiento que se ve en Semana y Resumen.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/projects` | Listar | VIEWER |
| POST | `/projects` | Crear (solo el nombre es obligatorio) | EDITOR |
| GET | `/projects/{projectId}` | Detalle | VIEWER |
| PUT | `/projects/{projectId}` | Editar | EDITOR |
| DELETE | `/projects/{projectId}` | Borrar (lógico) | EDITOR |
| GET | `/projects/{projectId}/summary` | Presupuesto, pagado, estados por trabajo y pagos programados | VIEWER |
| POST | `/projects/{projectId}/areas` | Agregar área | EDITOR |
| PUT | `/projects/{projectId}/areas/{areaId}` | Editar área | EDITOR |
| DELETE | `/projects/{projectId}/areas/{areaId}` | Borrar área | EDITOR |
| POST | `/projects/{projectId}/items` | Agregar trabajo | EDITOR |
| PUT | `/projects/{projectId}/items/{itemId}` | Editar trabajo | EDITOR |
| DELETE | `/projects/{projectId}/items/{itemId}` | Borrar trabajo | EDITOR |
| POST | `/projects/{projectId}/payments` | Registrar un pago (crea el movimiento con el vínculo al proyecto y al trabajo) | EDITOR |
| POST | `/projects/{projectId}/payment-plan` | Programar pagos acordados (movimientos PLANNED) | EDITOR |

**Códigos de error de negocio de este paso:** `AMOUNT_MUST_BE_POSITIVE`, `AREA_NOT_EMPTY`, `ITEM_HAS_PAYMENTS`, `ITEM_NOT_IN_PROJECT`, `PROJECT_HAS_PAYMENTS`.

**Reglas y decisiones:**

- Solo el nombre es obligatorio; estado por defecto `IDEA`; `endDate` no antes de `startDate`
- **Presupuesto** = `budgetTotal` manual; si no hay, la suma de los trabajos (ADR 0031). **Pagado** = egresos `POSTED` vinculados al proyecto (con o sin trabajo), en la moneda base
- **Estado de un trabajo** calculado en `ItemStatus`: `PENDING` (nada pagado), `PARTIAL` (menos que el presupuesto), `PAID` (igual, o pagado sin presupuesto), `OVER_BUDGET` (más)
- `createPayment`: un solo movimiento (egreso `POSTED`, o `PLANNED` si se pide) con `projectId`/`projectItemId` y la categoría «Proyectos»; el trabajo debe ser del proyecto (422 `ITEM_NOT_IN_PROJECT`); acepta `Idempotency-Key`
- `createPaymentPlan`: crea movimientos `PLANNED` con las fechas; «Pago 3 de 4» se deduce por el orden de fecha
- Borrados: proyecto con pagos 409 `PROJECT_HAS_PAYMENTS` (se cancela); área con trabajos 409 `AREA_NOT_EMPTY`; trabajo con pagos 409 `ITEM_HAS_PAYMENTS`. Los pagos programados también cuentan
- Todo movimiento vinculado, también desde `/transactions`, exige un proyecto sin borrar y un trabajo de ese proyecto
- `projectSummary`: `durationWeeks` desde las fechas del proyecto o de sus trabajos

**Piezas a crear:**

- Dominio: `Project`, `ProjectArea`, `ProjectItem`, `ProjectStatus`, `ItemStatus`, `ProjectProgress`, `ProjectProgressCalculator`
- Puertos: casos de uso de proyectos/áreas/trabajos/pagos, `ProjectRepository`, `ProjectPaymentsQueryPort` (SQL con lo pagado por trabajo)
- Adaptadores: `ProjectController`, repositorios R2DBC

**Trampas a evitar:**

- No dupliques movimientos: el pago **es** el movimiento; el resumen lo lee de `transactions`
- Verifica que `areaId` y `itemId` pertenezcan al `projectId` de la ruta
- Los listados de pagos de un proyecto usan el filtro `projectId` de `GET /transactions`

**Pruebas a escribir:**

- `ProjectProgressCalculator` con todos los estados y pagos sin trabajo
- Resumen con áreas, trabajos sin área y pagos programados (Testcontainers)

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Proyecto con un trabajo de 2,000: pagar 1,000 lo deja `PARTIAL`; pagar 1,000 más, `PAID`
- El pago aparece en `GET /transactions` y en el reporte semanal

**Commit sugerido:** `feat(projects): proyectos, áreas, trabajos y pagos`

### Paso 9: Metas de ahorro, ficha y aportes

**Dividido en dos entregas.** 9A (**hecho**): metas, ficha, lugares, rubros, aportes y `GET /savings/summary` (17 endpoints). 9B (**hecho**): `cover`, `progress`, `projection` y `term-options`, más dos nuevos en el contrato: ver la foto y borrar un aporte de seguimiento (6 endpoints).

**Depende de:** Paso 4.  **Tablas:** `savings_goals`, `goal_places`, `goal_items`, `savings_contributions`, `assets`, `asset_contents`; escritura en `transactions` vía `LedgerFacade`.

**Objetivo.** Metas con detalle opcional (ficha, lugares, rubros), aportes (con o sin movimiento real) y las proyecciones del simulador.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/savings/goals` | Listar metas | VIEWER |
| POST | `/savings/goals` | Crear meta (solo el nombre es obligatorio) | EDITOR |
| GET | `/savings/goals/{goalId}` | Detalle | VIEWER |
| PUT | `/savings/goals/{goalId}` | Editar | EDITOR |
| DELETE | `/savings/goals/{goalId}` | Borrar (lógico) | EDITOR |
| PUT | `/savings/goals/{goalId}/profile` | Ficha: destino, duración, frase y notas | EDITOR |
| POST | `/savings/goals/{goalId}/cover` | Subir la foto de la meta | EDITOR |
| GET | `/savings/goals/{goalId}/cover` | Ver la foto (con sesión) | VIEWER |
| DELETE | `/savings/goals/{goalId}/cover` | Quitar la foto (paso 10) | EDITOR |
| GET | `/savings/goals/{goalId}/places` | Lugares por visitar | VIEWER |
| POST | `/savings/goals/{goalId}/places` | Agregar lugar | EDITOR |
| PUT | `/savings/goals/{goalId}/places/{placeId}` | Editar lugar | EDITOR |
| DELETE | `/savings/goals/{goalId}/places/{placeId}` | Borrar lugar | EDITOR |
| GET | `/savings/goals/{goalId}/items` | Presupuesto por rubros | VIEWER |
| POST | `/savings/goals/{goalId}/items` | Agregar rubro (es una parte del monto objetivo; sin monto, vale la suma de los rubros) | EDITOR |
| PUT | `/savings/goals/{goalId}/items/{itemId}` | Editar rubro | EDITOR |
| DELETE | `/savings/goals/{goalId}/items/{itemId}` | Borrar rubro | EDITOR |
| GET | `/savings/goals/{goalId}/progress` | Avance, promedio real y fecha estimada | VIEWER |
| GET | `/savings/goals/{goalId}/projection` | Simulador: cuánto tardas con un aporte mensual | VIEWER |
| GET | `/savings/goals/{goalId}/term-options` | Opciones por plazo (1, 2, 3, 5, 7, 10, 15 años) y plazo libre | VIEWER |
| GET | `/savings/goals/{goalId}/contributions` | Aportes | VIEWER |
| POST | `/savings/goals/{goalId}/contributions` | Agregar aporte (seguimiento o transferencia real) | EDITOR |
| DELETE | `/savings/goals/{goalId}/contributions/{contributionId}` | Borrar un aporte de seguimiento | EDITOR |
| GET | `/savings/summary` | Resumen de ahorro de todo el espacio | VIEWER |

**Códigos de error de negocio de este paso:** `AMOUNT_MUST_BE_POSITIVE`, `FILE_TOO_LARGE`, `FILE_TYPE_NOT_ALLOWED`, `GOAL_NO_TARGET`, `TRANSFER_SAME_ACCOUNT`.

**Reglas y decisiones:**

- Solo el nombre es obligatorio; estado `IDEA`; moneda por defecto la base del espacio
- `targetAmount` es el monto manual; sin él, **se calcula** como la suma de los rubros (ADR 0032)
- Aporte: solo seguimiento (solo `amount`) o transferencia real de `fromAccountId` a `toAccountId`, que crea una `TRANSFER` y guarda su `transactionId`; monto negativo = retiro (la cuenta de ahorro es la de origen) y no puede pasar de lo ahorrado; acepta `Idempotency-Key`; con cuentas de distinta moneda usa `exchangeRate` o el último guardado
- Corregir o borrar esa transferencia desde `/transactions` corrige o borra el aporte
- `saved` = suma de aportes; `progressPct = saved / target × 100` (vacío sin monto)
- `averageMonthly` = promedio del mes en curso y los 5 anteriores (los meses sin aporte cuentan 0); `monthsToGoal` y `estimatedDate` usan `plannedMonthly` o, si no hay, el promedio
- Proyección: `meses = ⌈falta / aporte⌉`; con `expectedReturnRate` r, interés compuesto mensual `i = (1+r)^(1/12) − 1` y `n = ln(1 + falta·i/aporte) / ln(1+i)`; `requiredMonthly` si hay fecha objetivo
- Opciones por plazo: 1, 2, 3, 5, 7, 10 y 15 años (`falta / (años·12)`, con rendimiento si lo hay); `reachable` si cabe en el promedio real; `years` agrega `custom`; sin monto, 422 `GOAL_NO_TARGET`
- Foto: `multipart/form-data` (no base64: agranda el archivo un tercio y obliga a cargarlo entero en memoria); JPEG, PNG o WebP de hasta 5 MB validando el contenido real (no solo la extensión); se guarda en PostgreSQL (`asset_contents`), detrás de `CoverAssetRepository`
- Borrar la meta es lógico; los aportes de seguimiento se van con ella y las transferencias reales ya hechas se conservan como movimientos; implementa `AccountUsageContributor` por `linkedAccountId`

**Piezas a crear:**

- Dominio: `SavingsGoal`, `GoalPlace`, `GoalItem`, `Contribution`, `ProjectionStrategy` (`SimpleProjection`, `CompoundProjection`), `GoalForecast`
- Puertos: casos de uso de metas/ficha/aportes/consultas, `GoalRepository`, `ContributionRepository`, `CoverAssetRepository`
- Adaptadores: `SavingsController`, `GoalForecastController`, repositorios R2DBC

**Trampas a evitar:**

- **Hueco del contrato (resuelto en 9B):** `coverUrl` apuntaba a un archivo sin endpoint para servirlo. Se añadió `GET /savings/goals/{goalId}/cover` (con sesión)
- Multipart en WebFlux: `@RequestPart("file") Mono<FilePart>` y ajusta `spring.codec.max-in-memory-size`
- Las fórmulas son dominio puro: pruébalas con los ejemplos del contrato (falta 112,000 a 1,500/mes = 75 meses; en 5 años, 1,866.67 al mes)

**Pruebas a escribir:**

- `GoalForecast` con casos numéricos y con rendimiento
- Aporte con transferencia real: el saldo de las cuentas cambia y la meta suma
- Subida de foto: tipo inválido, tamaño excedido, éxito

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Meta de 120,000 con 8,000 ahorrados: `projection?monthly=1500` da 75 meses; `term-options` da 1,866.67 para 5 años
- Un aporte con transferencia aparece en `GET /accounts/balances`

**Commit sugerido:** `feat(savings): metas, ficha, aportes, proyecciones y foto de portada`

### Paso 10: Reportes completos y exportación (reports B)

**Depende de:** Pasos 5, 6, 7.  **Tablas:** Lectura de `transactions`, `categories`, `installments`, `recurring_rules`.

**Objetivo.** El resto de la pantalla Reportes.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/reports/by-category` | Categorías, con comparación contra el promedio | VIEWER |
| GET | `/reports/net-savings` | Ahorro neto por mes | VIEWER |
| GET | `/reports/commitments` | Compromisos próximos: cuotas, pagos programados y recurrentes | VIEWER |
| GET | `/reports/card-purchases-by-category` | Compras con tarjeta por categoría (para el criterio al pagar) | VIEWER |
| GET | `/reports/export.csv` | Exportar movimientos del rango en CSV | VIEWER |

**Reglas y decisiones:**

- `byCategory`: monto por categoría del rango; con `compare=avg6m` el promedio mensual de los 6 meses anteriores al rango y `variationPct = (monto − promedio) / promedio × 100`
- `netSavings`: `months` por defecto 6 (máximo 24), neto por mes y promedio
- `commitments`: `months` por defecto 3 (máximo 12); por mes = cuotas pendientes que vencen + movimientos `PLANNED` con fecha en el mes + reglas recurrentes activas que aún no generaron su movimiento ese mes
- `cardPurchasesByCategory`: egresos en cuentas `CREDIT_CARD` por categoría (para el criterio `ON_PAYMENT`)
- `exportCsv`: `text/csv`, UTF-8 con cabecera, `Content-Disposition: attachment`; columnas fecha, tipo, estado, cuenta, categoría, monto, moneda, tipo de cambio, monto base, nota, proyecto y cuenta destino; **escapa comillas y saltos de línea** y evita inyección de fórmulas (prefijar `'` a celdas que empiecen con `=`, `+`, `-` o `@`)

**Piezas a crear:**

- Ampliar `ReportQueryPort` y `ReportController`; el CSV se arma por filas (flujo) para no cargar todo en memoria

**Trampas a evitar:**

- Las cuotas y las reglas recurrentes están en otros módulos: el reporte las lee con SQL (es de solo lectura), no llama a sus casos de uso
- Para rangos grandes, el CSV debe transmitirse por partes

**Pruebas a escribir:**

- Datos fijos con Testcontainers: variación contra el promedio, compromisos con cuotas + recurrentes + planificados
- CSV con comas, comillas y saltos de línea

**Criterios de aceptación** (se comprueban con la colección de Postman):

- «Comida» 1,500 contra promedio 1,480 da +1.35 %
- El CSV abre bien en una hoja de cálculo

**Commit sugerido:** `feat(reports): categorías, ahorro neto, compromisos y exportación CSV`

### Paso 11: Presupuestos e importación CSV

**Depende de:** Paso 4.  **Tablas:** `budgets`, `import_batches`, `import_rows`.

**Objetivo.** Límites mensuales por categoría y carga masiva de movimientos.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/budgets` | Listar | VIEWER |
| POST | `/budgets` | Crear o actualizar | EDITOR |
| DELETE | `/budgets/{budgetId}` | Borrar | EDITOR |
| POST | `/imports` | Subir archivo | EDITOR |
| GET | `/imports/{batchId}` | Previsualizar: columnas, duplicados y errores | VIEWER |
| POST | `/imports/{batchId}/confirm` | Confirmar la importación | EDITOR |
| DELETE | `/imports/{batchId}` | Deshacer el lote | EDITOR |

**Códigos de error de negocio de este paso:** `FILE_TOO_LARGE`, `FILE_TYPE_NOT_ALLOWED`, `IMPORT_INVALID_STATE`.

**Reglas y decisiones:**

- Presupuesto único por categoría y mes (`upsert`); `month` `YYYY-MM` se guarda como primer día del mes
- Importación en tres tiempos: **subir** (hasta 10 MB, CSV o Excel) → **previsualizar** (OK, DUPLICATE, ERROR por fila) → **confirmar** (crea movimientos solo de las filas OK) → **deshacer** (borra lógicamente lo creado)
- Duplicado = misma fecha, monto y nota que un movimiento existente
- Estados del lote: `UPLOADED` → `PREVIEWED` → `CONFIRMED` | `UNDONE` (409 `IMPORT_INVALID_STATE` si no corresponde)
- **Mapeo de columnas (resuelto):** por el nombre de la cabecera, en español o inglés (ADR 0018)

**Piezas a crear:**

- `budgets`: `Budget`, `UpsertBudgetUseCase`, repositorio y `BudgetController`
- `imports`: `ImportBatch`, `ImportRow`, `DuplicateDetector`, `ImportParser` (estrategia) con `CsvImportParser`; casos de uso de subir/previsualizar/confirmar/deshacer; `ImportController`; crea movimientos por `LedgerFacade`

**Trampas a evitar:**

- Agrega la librería de CSV (por ejemplo Apache Commons CSV) y valida el tipo real del archivo
- Cada fila es una unidad: un error no debe tumbar todo el lote
- Confirmar y deshacer deben ser transaccionales

**Pruebas a escribir:**

- Parser con archivos con tildes, comillas, separadores distintos y filas inválidas
- Confirmar y deshacer dejan los saldos como estaban

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Importar un CSV pequeño, previsualizar (con una fila duplicada y una errónea), confirmar y deshacer

**Commit sugerido:** `feat(budgets,imports): presupuestos e importación CSV`

### Paso 12: Auditoría

**Depende de:** Pasos 3 a 9.  **Tablas:** `audit_log` (con `request_id`).

**Objetivo.** Historial de cambios del espacio, con el `requestId` de cada cambio.

**Endpoints** (del contrato):

| Método | Ruta | Qué hace | Rol |
|---|---|---|---|
| GET | `/audit-log` | Historial del espacio | OWNER |

**Reglas y decisiones:**

- Solo el dueño lo consulta; paginación por cursor igual que `GET /transactions`
- Se alimenta de los **eventos de dominio** de los demás módulos (`TransactionPosted`, `AccountChanged`, `ProjectChanged`, …) que ya llevan `requestId`, `userId` y `workspaceId` (ver paso 4)
- El campo `changes` guarda antes y después **sin datos sensibles** (nunca contraseñas ni tokens)

**Piezas a crear:**

- Listeners por módulo que traducen eventos a `RecordAuditEntryUseCase`; `AuditController`; `R2dbcAuditRepository`

**Trampas a evitar:**

- Un fallo de auditoría no debe tumbar la operación principal (decide: mismo transaction o asíncrono con reintento)
- Define qué eventos se auditan para no llenar la tabla

**Pruebas a escribir:**

- Un cambio genera una entrada con su `requestId`; los datos sensibles no aparecen

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Hacer un cambio, copiar su `requestId` del error o de la respuesta y encontrarlo en el historial y en los logs

**Commit sugerido:** `feat(audit): historial de cambios con requestId`

### Paso 13: Cierre del backend: endurecimiento y operación

**Depende de:** Pasos 1 a 12.  **Tablas:** —

**Objetivo.** Dejar el backend listo para usarse de verdad.

**Reglas y decisiones:**

- **Flyway:** adoptar con `baseline-on-migrate: true` y `baseline-version: 9`; las migraciones nuevas son `V15…`
- **Correo real:** hecho en el paso 14 (ADR 0021)
- **Límites de pedidos** en `register`, `forgot-password`, `reset-password` y en la aceptación de invitaciones (por IP y por correo); mover el contador de intentos de login a un almacén compartido si habrá más de una instancia
- **CORS** solo para el origen del frontend; cabeceras de seguridad (HSTS, `X-Content-Type-Options`, `Referrer-Policy: no-referrer`); actuator público solo en `health`
- **Claves JWT** de producción desde secretos y `JWT_GENERATE_KEYS_IF_MISSING=false`; endpoint JWKS y rotación con dos claves
- **Pruebas de integración** con Testcontainers para todos los repositorios y una prueba de contrato que compare los controladores con `openapi.yaml`
- **Operación:** logs en JSON, métricas con Micrometer, `Dockerfile` y `docker-compose` con el API, backups programados y prueba de restauración, despliegue con HTTPS
- **Rendimiento:** revisar con `EXPLAIN` los reportes y los listados; caché corta de la comprobación de sesión si hace falta
- **Huecos del contrato por cerrar:** servir la foto de la meta, mapeo de columnas de la importación, **restaurar movimientos** de la papelera, abandonar un espacio (que un miembro se salga)
- **Sesiones:** listar las sesiones activas, «cerrar sesión en otros dispositivos» y limitar su cantidad (por ejemplo 5, anulando la más antigua)
- **Limpieza:** job de sesiones, enlaces e importaciones sin confirmar. Lo borrado lógicamente no se purga (ADR 0020)

**Piezas a crear:**

- Sin módulos nuevos: son tareas transversales

**Trampas a evitar:**

- No dejes `MAIL_ENABLED=false` en producción: el enlace de recuperación quedaría en el log

**Pruebas a escribir:**

- Suite completa en verde en CI con Testcontainers

**Criterios de aceptación** (se comprueban con la colección de Postman):

- Despliegue en un servidor con HTTPS, correo real, backup y restauración probados

**Commit sugerido:** `chore: endurecimiento, correo real, CORS, límites y despliegue`

## 6. Plan del frontend (`finanzas-web`)

> **Estado:** F0 a F9 y F10A a F10E3 hechos; F10F0 a F10F2 también; F10F3 (anotar sin conexión) queda para más adelante; F11 y F10G (publicación) hechos el 2026-12-31. El detalle de cada paso está en `finanzas-web/docs/02-PLAN.md`.

El diseño ya está hecho: el canvas con **41 pantallas** (enlace en `04-FRONT.md`). El trabajo del front es construirlas sobre el contrato `openapi.yaml`. Cada paso del front necesita el paso de backend indicado.

| Paso | Qué se construye | Necesita backend |
|---|---|---|
| F0 · Fundación del repo `finanzas-web` · **Hecho** | Angular estable (componentes standalone, signals, OnPush, TypeScript estricto, ESLint y Prettier); estructura por funcionalidades con carga diferida; tokens de diseño (sección 5 de `04-FRONT.md`); cliente HTTP **generado desde `openapi.yaml`**; interceptores: `Authorization`, **renovación automática** (ante un 401 `AUTH_TOKEN_INVALID` pide un `refresh` una sola vez y reintenta las peticiones en espera), `X-Request-Id` (`crypto.randomUUID()`), `X-Workspace-Id` y traducción de `problem+json` (mostrar el `code`/`detail` y el `requestId` como «código de soporte»); `LOCALE_ID` y moneda por espacio; layout responsive (barra lateral, riel y barra inferior) | paso 1 |
| F1 · Acceso · **Hecho** | Login, Crear cuenta, Recuperar contraseña, Revisa tu correo, Nueva contraseña, Cambiar contraseña. El refresh token va en `localStorage` y el access, en memoria | paso 1 |
| F2 · Espacios y ajustes · **Hecho** | Configuración inicial (zona detectada con `Intl`), Cambiar de espacio, Ajustes (workspace, miembros y roles, módulos activos), Invitar miembro (correo, WhatsApp `wa.me`, copiar enlace), Confirmar correo, Aceptar invitación e Invitación sin cuenta (el token se lee del fragmento `#token=` y se limpia la URL) | paso 2 |
| F3 · Cuentas y categorías · **Hecho** | Cuentas (web y móvil), Nueva cuenta, Estado de cuenta de tarjeta, gestión de categorías en Ajustes | pasos 3 y 20 |
| F4 · Movimientos (4A, **Hecho**), Semana y Resumen (4B) | Nuevo movimiento (web), Registro rápido (móvil, con `Idempotency-Key`; la cola sin conexión, en F10), Editar movimiento, Semana (web) y agenda (móvil), Resumen (web y móvil) | paso 4, 5 |
| F5 · Recurrentes y cuotas | Cuotas (web y móvil), Nueva compra en cuotas, pendientes del Resumen y alta de reglas recurrentes | paso 6, 7 |
| F6 · Proyectos | Proyectos (lista y detalle, web y móvil), Nuevo pago de proyecto, Crear proyecto (mínimo y luego detalle opcional) | paso 8 |
| F7 · Metas | Metas, Ficha de meta, Agregar aporte, Editar ficha (con foto), Crear meta, simulador y opciones por plazo | paso 9 |
| F8 · Reportes | Reportes (web y móvil) y exportación CSV | paso 5, 10 |
| F9 · Presupuestos, importación y auditoría | Presupuestos por categoría, importación CSV (subir, previsualizar, confirmar, deshacer) e historial | paso 11, 12 |
| F10 · Pulido | Estados vacíos, modo oscuro, accesibilidad (WCAG 2.2 AA), PWA instalable con modo sin conexión, pruebas de componentes y E2E (Playwright en móvil y escritorio), rendimiento y despliegue | paso 13 |

**Flujo de sesión del front:** al registrarse la persona ya queda con sesión (la respuesta trae tokens y `user`) y entra a la app sin pasar por el login; al abrir la app con tokens guardados se llama a `GET /me` y `GET /workspaces`; si se inicia sesión estando ya con una sesión abierta, primero `POST /auth/logout` con el refresh token anterior para no dejar sesiones huérfanas; cada dispositivo tiene su propia sesión.

**Notas técnicas del front:** `openapi.yaml` es la fuente de tipos y clientes (se regenera cuando cambia el contrato); el espacio activo se guarda en el estado y viaja en `X-Workspace-Id`; la interfaz oculta acciones según el rol, pero el backend siempre vuelve a validar; el registro rápido funciona sin conexión con una cola local y `Idempotency-Key` por movimiento; accesibilidad y responsive se revisan en cada pantalla (móvil primero).

## 7. Decisiones abiertas y huecos del contrato

- **Correo real:** resuelto en el paso 14 (ADR 0021). Falta comprar el dominio y pasar de Gmail a Resend al publicar.
- **Almacenamiento de las fotos de metas:** resuelto en el 9B, en PostgreSQL (ADR 0016).
- **Quitar la foto de una meta** sin poner otra: resuelto en el paso 10 con `DELETE /savings/goals/{goalId}/cover`.
- **Mapeo de columnas de la importación** y **restaurar movimientos borrados**: resueltos (ADR 0018 y 0020).
- **Dónde guarda el frontend el refresh token:** resuelto en F1, en `localStorage` (`finanzas-web/docs/adr/0004`).
- **Abandonar un espacio:** resuelto en el paso 13. **Transferir la propiedad** sigue fuera del contrato.
- **Categorías iniciales:** eliminadas en el paso 22 (ADR 0029).
- **Rotación de claves JWT con JWKS** y caché de la comprobación de sesión: descartadas por ahora (ADR 0020).
- **Despliegue:** el perfil de producción ya existe (`07-DESPLIEGUE.md`). El piloto está hecho (`piloto/README.md`). Publicado el 2026-12-31: API en Render, base en Neon y web en Vercel.

## 8. Cómo cerrar un paso

1. Revisar los cambios (`git status`, `git diff`), `./gradlew test`, `./gradlew bootRun` y la colección de Postman.
2. Revisar los commits sugeridos, subir la rama y hacer el merge a `main`.
3. El estado «Hecho» (sección 2), las decisiones nuevas y `03-BACK.md` ya vienen actualizados en la entrega: solo hay que subirlos.
4. Pedir el siguiente paso en un mensaje nuevo con la plantilla de la sección 1.
