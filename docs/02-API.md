# API (contrato OpenAPI)

> Documento de la capa **API** del proyecto Finanzas Personales · versión 1.0 · estado: cierre de la fase 0.
> Es autosuficiente: trae las reglas de negocio y la arquitectura que esta capa necesita, el estado actual y lo pendiente. Índice general: `00-INDICE.md`.

## 1. Estado actual

- **Hecho:** contrato **contract-first** en `finanzas-api/src/main/resources/static/openapi.yaml` (OpenAPI 3.0.3, validado): **96 rutas, 135 operaciones, 111 esquemas**. Swagger UI lo muestra en `http://localhost:8080/swagger-ui.html`. Cada operación documenta qué hace, qué pantallas la usan, sus reglas de negocio, sus errores y cómo probarla; cada campo tiene descripción y ejemplo; hay un catálogo de errores de negocio (sección 8).
- **Implementado completo.** Una prueba (`FinanzasApiApplicationTests`) compara las rutas del código con las del contrato: si se separan, falla.
- **Fuente de verdad:** el YAML. El frontend genera sus clientes y tipos desde él; todo cambio de API se hace primero en el contrato.

## 2. Convenciones

- **Base:** `/api/v1` (declarado en `servers`); versionado por prefijo.
- **Autenticación:** `Authorization: Bearer <JWT>`. Access token corto (~15 min) y refresh token con rotación. La exigencia es **global**: todos los endpoints piden JWT salvo los públicos (`/auth/register`, `/auth/login`, `/auth/refresh`, `/auth/forgot-password`, `/auth/reset-password`, `/invitations/preview`, `/invitations/decline`). El JWT se firma con **RS256** (RSA 2048) y cada access token está ligado a una sesión: al renovar, cerrar sesión o cambiar la contraseña, los access tokens anteriores dejan de servir de inmediato.
- **Espacio activo:** los endpoints de negocio exigen la cabecera `X-Workspace-Id`, validada contra las membresías del usuario. El token identifica al usuario; la cabecera, el espacio. Un espacio ajeno responde 403.
- **Campos de las respuestas:** los que vienen siempre están en `required`. Los demás se omiten cuando no hay dato; nunca llegan como `null`.
- **Roles:** `OWNER`, `EDITOR`, `VIEWER`. Cada operación declara su mínimo en `x-required-role` (lectura: VIEWER; escritura: EDITOR; ajustes, miembros e invitaciones: OWNER).
- **Errores:** `application/problem+json` (RFC 7807) con `type`, `title`, `status`, `detail` y, si aplica, `errors[]` y `code`. 400 inválido, 401 sin sesión, 403 sin permiso, 404 no existe, 409 conflicto o versión desactualizada, 422 regla de negocio.
- **Idioma:** `Accept-Language` decide el de los mensajes de error y el del CSV exportado: español o inglés; sin ella, español. El `code` no cambia. Los correos van en el idioma de la cuenta (`User.locale`).
- **Idempotencia:** cabecera `Idempotency-Key` al crear movimientos, pagos de proyecto y aportes (reintentos y modo sin conexión). Única por espacio.
- **Trazabilidad:** toda petición lleva la cabecera `X-Request-Id` (UUID; si no la envías, el servidor genera una). Siempre vuelve en la respuesta, en el campo `requestId` de los errores y en todos los logs, y se guarda en `audit_log.request_id`. Con ese id se reconstruye qué pasó en una petición.
- **Tokens en el cuerpo:** los tokens de invitación y de recuperación de contraseña viajan siempre en el cuerpo (`POST /invitations/preview|accept|decline`, `POST /auth/reset-password`), nunca en la ruta ni en la query.
- **Editar sin pisar a otra persona:** `PUT /transactions/{id}` admite la `version` que tenía el movimiento al abrirlo. Si cambió, 409 `TRANSACTION_CHANGED`. Sin ella no se comprueba.
- **Servicio ocupado:** 503 `SERVICE_BUSY` con `Retry-After`. Se puede repetir igual.
- **Dinero:** número decimal en JSON con 2 decimales (`BigDecimal` en servidor, `NUMERIC(14,2)` en BD); monedas ISO de 3 letras.
- **Fechas:** `date` (`YYYY-MM-DD`) para fechas de negocio; `date-time` UTC para marcas de tiempo; meses `YYYY-MM`. "Hoy" y los límites de semana y mes se calculan con la zona horaria del espacio.
- **Paginación:** por cursor (`cursor`, `limit`) en listados grandes como `/transactions`.
- **Un movimiento, varias vistas:** pagos de proyecto, aportes y cuotas crean el mismo tipo de movimiento; no se duplican entre Semana, Resumen, Proyectos y Reportes.

## 3. Endpoints (135 operaciones)

"sesión" = requiere login pero no espacio; "público" = sin login.

### Tags del API y módulos del código

Cada tag pertenece a **un solo módulo**; un módulo puede reunir varios tags. Los tags agrupan el contrato según lo que busca quien consume la API; los módulos agrupan el código según dónde viven las reglas de negocio.

| Tag | Operaciones | Módulo (carpeta) | Controlador(es) |
|---|---|---|---|
| Auth | 15 | `identity` | AuthController, SessionController |
| Workspaces | 14 | `identity` | WorkspaceController, InvitationController |
| Accounts | 8 | `ledger` | AccountController |
| Categories | 4 | `ledger` | CategoryController |
| Transactions | 7 | `ledger` | TransactionController |
| ExchangeRates | 2 | `ledger` | ExchangeRateController |
| Recurring | 4 | `recurring` | RecurringRuleController |
| Installments | 6 | `installments` | InstallmentPlanController |
| Projects | 14 | `projects` | ProjectController |
| Savings | 24 | `savings` | SavingsController |
| Budgets | 3 | `budgets` | BudgetController |
| Reports | 7 | `reports` | ReportController |
| Imports | 4 | `imports` | ImportController |
| Audit | 1 | `audit` | AuditController |


### Auth: **Registro, sesión y contraseñas.** Pantallas: Crear cuenta, Login, Recuperar contraseña, Nueva contraseña, Cambiar contraseña. Casi todo es público. Registrarse crea también tu espacio propio, salvo con `createWorkspace: false`. Los tokens (recuperación de contraseña) viajan siempre en el cuerpo. *(módulo: identity)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| POST | `/auth/register` | Crear cuenta (y, si quieres, tu espacio propio) | público |
| POST | `/auth/login` | Iniciar sesión | público |
| POST | `/auth/refresh` | Renovar el token de acceso (rota el refresh token) | público |
| POST | `/auth/logout` | Cerrar sesión (revoca el refresh token) | sesión |
| POST | `/auth/forgot-password` | Pedir enlace de recuperación (respuesta siempre genérica) | público |
| POST | `/auth/reset-password` | Definir contraseña nueva con el token del correo | público |
| POST | `/auth/verify-email` | Confirmar mi correo con el token recibido | sesión |
| POST | `/auth/resend-verification` | Enviarme otra vez el correo de confirmación | sesión |
| POST | `/auth/change-password` | Cambiar contraseña (pide la actual) | sesión |
| GET | `/me` | Usuario actual | sesión |
| PUT | `/me` | Cambiar mi nombre | sesión |
| PUT | `/me/appearance` | Cambiar el color de la app | sesión |
| PUT | `/me/language` | Cambiar el idioma de la app y de los correos | sesión |
| POST | `/me/deletion` | Eliminar mi cuenta (dentro de unos días) | sesión |
| DELETE | `/me/deletion` | Conservar mi cuenta | sesión |
| GET | `/me/sessions` | Mis sesiones abiertas (hasta 5) | sesión |
| DELETE | `/me/sessions` | Cerrar las demás sesiones | sesión |
| DELETE | `/me/sessions/{sessionId}` | Cerrar una sesión | sesión |

### Workspaces: **Espacios, ajustes, miembros e invitaciones.** Un **espacio** es un conjunto independiente de datos, moneda y miembros; cada persona tiene el suyo y puede pertenecer a otros. Roles: dueño, editor y visualizador. Pantallas: Cambiar de espacio, Ajustes, Invitar miembro, Aceptar invitación. Las invitaciones se comparten por correo, WhatsApp o enlace; el token va en el cuerpo. *(módulo: identity)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/workspaces` | Mis espacios | sesión |
| POST | `/workspaces` | Crear espacio nuevo (quedas como dueño) | sesión |
| GET | `/workspaces/{workspaceId}` | Detalle del espacio | VIEWER |
| PUT | `/workspaces/{workspaceId}/settings` | Moneda base, zona horaria, semana, criterio de tarjetas y módulos | OWNER |
| POST | `/workspaces/{workspaceId}/deletion` | Eliminar un espacio (dentro de unos días) | OWNER |
| DELETE | `/workspaces/{workspaceId}/deletion` | Conservar un espacio | OWNER |
| POST | `/workspaces/{workspaceId}/transfer` | Pasar un espacio a otro miembro, en el momento | OWNER |
| POST | `/workspaces/{workspaceId}/leave` | Salir de un espacio (pide la contraseña) | VIEWER |
| GET | `/workspaces/{workspaceId}/members` | Miembros y roles | VIEWER |
| PUT | `/workspaces/{workspaceId}/members/{userId}/role` | Cambiar rol de un miembro | OWNER |
| DELETE | `/workspaces/{workspaceId}/members/{userId}` | Quitar a un miembro; cualquiera puede quitarse a sí mismo | OWNER |
| GET | `/workspaces/{workspaceId}/invitations` | Invitaciones pendientes | OWNER |
| POST | `/workspaces/{workspaceId}/invitations` | Invitar a alguien (devuelve el enlace para correo, WhatsApp o copiar; con `sendEmail: false` no envía correo). Con el rol `OWNER` y la contraseña, quien acepte se queda con el espacio | OWNER |
| DELETE | `/workspaces/{workspaceId}/invitations/{invitationId}` | Revocar una invitación | OWNER |
| GET | `/me/invitations` | Invitaciones pendientes para mi correo (informativo: se aceptan con el enlace) | sesión |
| POST | `/invitations/preview` | Ver una invitación con su token (para mostrarla antes de iniciar sesión) | público |
| POST | `/invitations/accept` | Aceptar una invitación (requiere sesión; si no hay cuenta se crea primero) | sesión |
| POST | `/invitations/decline` | Rechazar una invitación | público |

### Accounts: **Cuentas y estados de cuenta de tarjeta.** Cuentas con nombre libre (efectivo, ahorro, tarjeta o un tipo propio). Las tarjetas tienen día de corte y de pago por defecto, ajustables mes a mes con el estado de cuenta. Pantallas: Cuentas, Nueva cuenta, Estado de cuenta de tarjeta. *(módulo: ledger)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/accounts` | Listar cuentas | VIEWER |
| POST | `/accounts` | Crear cuenta (nombre libre) | EDITOR |
| GET | `/accounts/balances` | Saldo de cada cuenta y total en moneda base | VIEWER |
| GET | `/accounts/{accountId}` | Detalle | VIEWER |
| PUT | `/accounts/{accountId}` | Editar | EDITOR |
| DELETE | `/accounts/{accountId}` | Archivar o borrar (borrado lógico). Con `?withTransactions=true` (OWNER), borrarla con sus movimientos | EDITOR |
| GET | `/accounts/{accountId}/deletion-preview` | Qué pasaría al borrarla con sus movimientos | EDITOR |
| POST | `/accounts/{accountId}/restore` | Reactivar una archivada | EDITOR |
| GET | `/account-types` | Listar los tipos de cuenta propios | VIEWER |
| POST | `/account-types` | Crear un tipo | EDITOR |
| PUT | `/account-types/{typeId}` | Cambiarle el nombre | EDITOR |
| DELETE | `/account-types/{typeId}` | Borrarlo, si ninguna cuenta lo usa | EDITOR |
| GET | `/accounts/{accountId}/statements` | Estados de cuenta de una tarjeta | VIEWER |
| PUT | `/accounts/{accountId}/statements/{period}` | Fechas reales de corte y pago de un mes | EDITOR |

### Categories: **Categorías.** Clasifican ingresos y egresos; admiten subcategorías. Un espacio nuevo empieza sin ninguna. *(módulo: ledger)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/categories` | Listar | VIEWER |
| POST | `/categories` | Crear | EDITOR |
| PUT | `/categories/{categoryId}` | Editar | EDITOR |
| DELETE | `/categories/{categoryId}` | Borrar (lógico) | EDITOR |
| POST | `/categories/{categoryId}/restore` | Reactivar una archivada | EDITOR |

### Transactions: **Movimientos: un solo registro, varias vistas.** Núcleo del sistema: ingreso, egreso o transferencia. Pagos de proyecto, aportes y cuotas son este mismo movimiento. `POSTED` es real; `PLANNED` es pendiente. Pantallas: Nuevo movimiento, Registro rápido, Editar movimiento, Semana, Resumen. *(módulo: ledger)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/transactions` | Listar con filtros y paginación por cursor | VIEWER |
| POST | `/transactions` | Registrar movimiento | EDITOR |
| GET | `/transactions/{transactionId}` | Detalle | VIEWER |
| PUT | `/transactions/{transactionId}` | Editar | EDITOR |
| DELETE | `/transactions/{transactionId}` | Eliminar (va a la papelera) | EDITOR |
| POST | `/transactions/{transactionId}/confirm` | Confirmar un movimiento pendiente (PLANNED a POSTED) | EDITOR |
| POST | `/transactions/{transactionId}/restore` | Restaurar un movimiento borrado | EDITOR |

### ExchangeRates: **Tipos de cambio sugeridos.** Cada movimiento en otra moneda guarda su tipo de cambio (editable) y su equivalente en la moneda base. Aquí se guardan los tipos de cambio para sugerirlos. *(módulo: ledger)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/exchange-rates` | Tipos de cambio usados | VIEWER |
| POST | `/exchange-rates` | Guardar un tipo de cambio | EDITOR |
| PUT | `/exchange-rates` | Guardar o corregir el de un día | EDITOR |

### Recurring: **Gastos e ingresos recurrentes.** Reglas que generan un movimiento cada mes. Un job las ejecuta sin duplicar. *(módulo: recurring)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/recurring-rules` | Listar | VIEWER |
| POST | `/recurring-rules` | Crear | EDITOR |
| PUT | `/recurring-rules/{ruleId}` | Editar | EDITOR |
| DELETE | `/recurring-rules/{ruleId}` | Borrar | EDITOR |
| POST | `/recurring-rules/{ruleId}/register` | Registrar la próxima vez con su fecha y monto reales | EDITOR |

### Installments: **Compras en cuotas.** Planes de cuotas sobre tarjetas con cronograma estimado y pago del monto real. Pantallas: Cuotas, Nueva compra en cuotas. *(módulo: installments)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/installment-plans` | Listar planes | VIEWER |
| POST | `/installment-plans` | Crear plan (genera el cronograma estimado) | EDITOR |
| GET | `/installment-plans/{planId}` | Detalle con cronograma | VIEWER |
| DELETE | `/installment-plans/{planId}` | Borrar plan | EDITOR |
| POST | `/installment-plans/{planId}/installments/{number}/pay` | Pagar una cuota por separado, con el monto real. La web ya no lo usa | EDITOR |
| PUT | `/installment-plans/{planId}/installments/{number}/paid` | Marcar una cuota como pagada o pendiente, sin mover dinero | EDITOR |

### Projects: **Proyectos: áreas, trabajos y pagos.** Todo es opcional salvo el nombre: un proyecto puede ser solo una idea o tener áreas, trabajos, fechas y pagos. Los pagos son movimientos. Pantallas: Proyectos, Nuevo pago de proyecto, Crear proyecto o meta. *(módulo: projects)*

| Método | Ruta | Qué hace | Rol mínimo |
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

### Savings: **Metas de ahorro.** Metas con ficha (destino, fecha, lugares, rubros), aportes, simulador y opciones por plazo. Solo el nombre es obligatorio. Pantallas: Metas, Ficha de meta, Agregar aporte, Editar ficha. *(módulo: savings)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/savings/goals` | Listar metas | VIEWER |
| POST | `/savings/goals` | Crear meta (solo el nombre es obligatorio) | EDITOR |
| GET | `/savings/goals/{goalId}` | Detalle | VIEWER |
| PUT | `/savings/goals/{goalId}` | Editar | EDITOR |
| DELETE | `/savings/goals/{goalId}` | Borrar (lógico) | EDITOR |
| PUT | `/savings/goals/{goalId}/profile` | Ficha: destino, duración, frase y notas | EDITOR |
| POST | `/savings/goals/{goalId}/cover` | Subir la foto de la meta | EDITOR |
| GET | `/savings/goals/{goalId}/cover` | Ver la foto de la meta | VIEWER |
| DELETE | `/savings/goals/{goalId}/cover` | Quitar la foto de la meta | EDITOR |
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
| DELETE | `/savings/goals/{goalId}/contributions/{contributionId}` | Borrar un aporte de solo seguimiento | EDITOR |
| GET | `/savings/summary` | Resumen de ahorro de todo el espacio | VIEWER |

### Budgets: **Presupuestos por categoría.** Límite mensual de gasto por categoría. *(módulo: budgets)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/budgets` | Listar | VIEWER |
| POST | `/budgets` | Crear o actualizar | EDITOR |
| DELETE | `/budgets/{budgetId}` | Borrar | EDITOR |

### Reports: **Reportes (solo lectura).** Respetan el criterio de tarjetas del espacio (al pagar o al comprar) y excluyen las transferencias entre cuentas propias. Pantallas: Reportes, Semana, Resumen. *(módulo: reports)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/reports/weekly` | Vista semanal | VIEWER |
| GET | `/reports/monthly` | Ingresos vs egresos por mes | VIEWER |
| GET | `/reports/by-category` | Categorías, con comparación contra el promedio | VIEWER |
| GET | `/reports/net-savings` | Ahorro neto por mes | VIEWER |
| GET | `/reports/commitments` | Compromisos próximos: cuotas, pagos programados y recurrentes | VIEWER |
| GET | `/reports/card-purchases-by-category` | Compras con tarjeta por categoría (para el criterio al pagar) | VIEWER |
| GET | `/reports/export.csv` | Exportar movimientos del rango en CSV | VIEWER |

### Imports: **Importación CSV o Excel.** Subir, previsualizar, confirmar y deshacer una importación de movimientos. *(módulo: imports)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| POST | `/imports` | Subir archivo | EDITOR |
| GET | `/imports/{batchId}` | Previsualizar: columnas, duplicados y errores | VIEWER |
| DELETE | `/imports/{batchId}` | Deshacer el lote | EDITOR |
| POST | `/imports/{batchId}/confirm` | Confirmar la importación | EDITOR |

### Backups: **Copia de seguridad.** Descargar un espacio entero en un archivo y volver a cargarlo como un espacio nuevo. *(módulo: backups)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/backups` | Descargar la copia del espacio | OWNER |
| POST | `/backups/restore` | Cargar una copia (sin `X-Workspace-Id`) | sesión |

### Audit: **Historial de cambios.** Historial del espacio; cada entrada guarda el `requestId` de la petición que hizo el cambio. *(módulo: audit)*

| Método | Ruta | Qué hace | Rol mínimo |
|---|---|---|---|
| GET | `/audit-log` | Historial del espacio | OWNER |

## 4. Flujos que cruzan varios endpoints

- Cada persona crea su cuenta y **recibe su propio espacio**, del que es dueña. Puede crear más espacios (personal, hogar, negocio) y pertenecer a espacios de otras personas con otro rol. Cambia entre ellos con el selector de espacios.
- Roles: **Dueño**, **Editor** (por ejemplo un socio) y **Visualizador** (por ejemplo quien audita). Un espacio tiene un dueño; la transferencia de propiedad queda para después.
- **No existe administrador global que vea finanzas.** Cada espacio lo ven solo sus miembros. Si más adelante hace falta soporte, se puede agregar un rol de plataforma limitado a gestionar cuentas (bloquear o desbloquear), sin acceso a datos financieros y con auditoría.
- Quien aloja la base de datos puede leerla técnicamente; por eso no habrá pantallas ni endpoints que expongan datos de otros espacios.
- Cada espacio es independiente (datos, moneda y miembros). Todos usan la misma app y los mismos módulos; en Ajustes se activan o desactivan los módulos de cada espacio (Cuotas, Metas de ahorro, Proyectos, Reportes). Resumen, Semana y Cuentas siempre están.
- **Dónde va una meta o un proyecto:** en el espacio cuyo dinero se usa. Ahorrar para un local con dinero personal es una meta de "Mis finanzas"; comprarlo con dinero del negocio es un proyecto de "Negocio". No hay transferencias entre espacios: el aporte de uno a otro se anota de cada lado (egreso en uno, ingreso en el otro). Idea futura: una vista consolidada de solo lectura para quien es dueño de varios espacios.

```
invitations(id, workspace_id, email, role, token_hash, expires_at, accepted_at, revoked_at, invited_by)
password_reset_tokens(id, user_id, token_hash, expires_at, used_at)
```

**Flujo de invitación:** el dueño escribe el correo y el rol → el sistema envía un correo con un enlace de un solo uso (caduca en 7 días, guardado como hash) → quien lo recibe abre el enlace: si ya tiene cuenta, inicia sesión y acepta; si no, crea su cuenta (con el correo de la invitación fijo) y entra directo al espacio. Además conserva su propio espacio. Si ya tiene cuenta, también ve la invitación pendiente dentro de la app. El dueño también puede compartir ese mismo enlace por WhatsApp o copiarlo, sin pasar por correo. El enlace lleva el token en el fragmento (`#token=...`), que el navegador no envía al servidor; el frontend lo lee y lo manda en el cuerpo de `POST /invitations/...`. Aceptar exige sesión con el mismo correo de la invitación.

**Flujo de recuperar contraseña:** pedir enlace con el correo → respuesta siempre genérica ("si el correo existe, te llegará un enlace") para no revelar qué correos están registrados → enlace de un solo uso (caduca en 15 minutos) → nueva contraseña → se revocan todos los refresh tokens. Dentro de Ajustes también hay "Cambiar contraseña" (pide la actual).

**Alta de cuenta y primer uso:** crear cuenta → se crea el usuario y su espacio → configuración inicial única (nombre del espacio, moneda base, zona horaria detectada, criterio de tarjetas, primera cuenta).

**Confirmar el correo:** al registrarse llega un enlace que vale 24 horas. Se confirma con la sesión de esa misma cuenta. Mientras tanto se usan las finanzas propias, pero no se invita ni se ven o aceptan invitaciones (403 `EMAIL_NOT_VERIFIED`). Recuperar la contraseña también lo confirma.

**Zona horaria:** el navegador la detecta (`Intl.DateTimeFormat().resolvedOptions().timeZone`) y se propone al crear el espacio, editable. No cambia sola: si luego se abre desde otra zona, la app pregunta si se quiere cambiar la del espacio, para no alterar los límites de semana y mes de datos existentes.

Enviar un correo siempre pasa por un servidor SMTP, propio o de un proveedor; el código solo le habla. En Spring Boot se usa `JavaMailSender` (`spring-boot-starter-mail`) ejecutado fuera del hilo reactivo, o la API HTTP del proveedor. En la arquitectura hexagonal es un puerto con varios adaptadores intercambiables:

- Puerto `SendEmailPort` en `application`.
- `SmtpEmailAdapter`: host, puerto, usuario y clave por variables de entorno.
- `LoggingEmailAdapter`: solo escribe el correo en el log; sirve sin servidor.
- Opcional: un adaptador de la API de un proveedor.

**Desarrollo:** Mailpit (SMTP falso de código abierto) como servicio en el `docker-compose`: SMTP en el puerto 1025 e interfaz web en el 8025 para ver los correos. No envía nada real.

**Producción** (cifras vistas en octubre y noviembre 2026; verificar antes de contratar):

| Opción | Costo para uso personal | Notas |
|---|---|---|
| Proveedor transaccional con plan gratis (Resend: 3,000 al mes con tope de 100 al día; Brevo: 300 al día) | 0 | Buena entrega; piden verificar un dominio. SendGrid ya no tiene plan gratis y Amazon SES quitó su capa gratuita a cuentas nuevas en julio 2026 (cobra por cada mil) |
| SMTP de Gmail u Outlook con contraseña de aplicación | 0 | Volumen muy bajo, sale desde una cuenta personal; aceptable para empezar |
| SMTP propio (por ejemplo Postfix) | Solo el servidor | Exige SPF, DKIM, DMARC y una IP con buena reputación; muchos VPS bloquean el puerto 25; suele caer en spam. No recomendado |

Se recomienda un dominio propio con SPF, DKIM y DMARC configurados. Con un volumen personal, el costo esperado es cero.

**Invitar por WhatsApp o enlace:** el diálogo de invitación ofrece tres canales con el mismo enlace de un solo uso: **correo**, **WhatsApp** y **copiar enlace**. El botón de WhatsApp abre `https://wa.me/?text=<mensaje con el enlace>`: WhatsApp se abre con el mensaje listo y el dueño solo elige el contacto y envía. No usa API de WhatsApp ni tiene costo. La recuperación de contraseña sí necesita correo (más adelante pueden sumarse códigos de recuperación).

**Plan para la demo:** Mailpit en desarrollo y, para probar con correos reales, el SMTP de Gmail u Outlook con contraseña de aplicación (requiere verificación en dos pasos y envía desde esa cuenta) o el plan gratis de un proveedor. El adaptador SMTP se configura solo con variables de entorno (`MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM`), así que pasar de uno a otro no toca el código. Invitación por WhatsApp o enlace disponible desde el inicio. Para producción se recomienda un proveedor con dominio propio.

Aislamiento de datos:
- Toda tabla de negocio tiene `workspace_id`.
- **Todo puerto de repositorio exige `WorkspaceId` como parámetro**; no existe un método que consulte sin él. Es imposible olvidar el filtro.
- El `workspace_id` sale del token y la membresía, nunca de un parámetro sin validar.
- Prueba automática por módulo: un usuario del workspace A nunca ve datos del B.
- Defensa extra opcional más adelante: Row Level Security en PostgreSQL.

---

## 5. Casos de uso por pantalla

| Pantalla | Qué muestra o permite | Casos de uso principales |
|---|---|---|
| Resumen | KPIs del mes, categorías, saldos, últimos movimientos, pendientes | `GetMonthlySummary`, `GetAccountBalances` |
| Semana | Calendario lunes a domingo, totales, promedio diario | `GetWeeklyView` |
| Registro rápido (móvil) | Egreso/ingreso/transferencia; si es proyecto: proyecto → trabajo → pago programado, saldo u otro | `RegisterTransaction`, `ConfirmPlannedTransaction` |
| Cuentas | Saldos, tarjetas (deuda, límite, corte/pago), registrar pago, abrir banco | `ManageAccounts`, `RegisterCardPayment` |
| Cuotas | Deuda total, dentro de cuotas, cronograma estimado vs real | `CreateInstallmentPlan`, `PayInstallment` |
| Metas | Lista, progreso, aportes, simulador, opciones por plazo | `CreateGoal`, `AddContribution`, `ProjectGoal` |
| Ficha de meta | Foto, destino, fecha, frase, lugares, presupuesto por rubros | `UpdateGoalProfile`, `ManageGoalPlaces` |
| Proyectos | Proyectos, áreas y trabajos, fechas, pagos acordados, estado | `CreateProject`, `ManageProjectItems`, `SchedulePayments` |
| Crear proyecto o meta | Formulario mínimo con extras opcionales ("+ Agregar") | `CreateProject`, `CreateGoal` |
| Reportes | Filtros, KPIs, gráficos, categorías vs promedio, compromisos | `GetReports*` |

Patrón de interfaz para lo opcional: el formulario de creación pide lo mínimo (nombre; opcionalmente monto) y muestra una lista "Después, cuando quieras" con botones "+ Agregar" por cada detalle. Los estados vacíos de cada sección invitan a agregar detalle sin exigirlo.

---

## 6. Reportes

| Reporte | Contenido | Notas |
|---|---|---|
| Ingresos vs egresos por mes | Barras por mes y promedios mensuales | Según el criterio de tarjetas (sección 6); excluye movimientos entre cuentas propias |
| Ahorro neto por mes | `ingresos − egresos` por mes y promedio | Tasa de ahorro = neto / ingresos |
| Categorías: este mes vs promedio | Monto, promedio de 6 meses y variación % | Subida de gasto en naranja, bajada en verde |
| Compromisos próximos | Cuotas pendientes + pagos `PLANNED` + recurrentes, por mes | Estimado |
| Filtros | Mes, 3 meses, 6 meses, año; por cuenta | |
| Exportar | CSV del rango filtrado | |

Consulta típica (semanal):

```sql
SELECT date_trunc('week', date) AS semana,
       SUM(CASE WHEN type = 'INCOME'  THEN amount END) AS ingresos,
       SUM(CASE WHEN type = 'EXPENSE' THEN amount END) AS egresos
FROM transactions
WHERE workspace_id = :ws AND status = 'POSTED' AND deleted_at IS NULL
  AND date BETWEEN :from AND :to
GROUP BY 1 ORDER BY 1;
```

Los reportes viven en `reports` como puertos de consulta con SQL directo (sección 3.5). Si un reporte se vuelve lento, se agrega una vista materializada o una tabla de resumen mensual sin tocar el dominio.

---

## 7. Reglas de negocio (todas las capas)

1. Un movimiento = un registro; las vistas son consultas.
2. **Criterio de tarjetas** (opción del espacio, por defecto `ON_PAYMENT`): *al pagar* — las compras con tarjeta se ven en Semana pero no suman al balance del mes, y el pago de la tarjeta suma como egreso; *al comprar* — la compra suma el día que se hace y el pago de la tarjeta es transferencia (no suma). Se usa una sola de las dos formas para no contar doble. Una devolución en la tarjeta y un traspaso entre tarjetas no suman en "al pagar". La tabla caso por caso está en `05-PLAN.md`, paso 5. Los reportes excluyen siempre los demás movimientos entre cuentas propias (aportes a ahorro, pagos de cuotas en modo "al comprar"). En modo "al pagar" se agrega la vista "Compras con tarjeta por categoría" para no perder el detalle.
3. La semana empieza según el espacio (`week_starts_on`) y "hoy" se calcula con su zona horaria. Las consultas agrupan con esa zona y ese inicio de semana.
4. Estados de trabajos de proyecto y de cuotas se derivan; no se escriben a mano.
5. Proyectos y metas nacen con solo el nombre; cada detalle es opcional y se puede agregar o quitar después.
6. Si hay trabajos o rubros, ellos determinan el total; si no, vale el total manual.
7. Pagar una tarjeta se **registra** en la app; la app no se conecta al banco ni ejecuta pagos. `payment_url` es solo un acceso directo opcional.
8. Fechas de corte y pago de tarjeta: valor por defecto en la cuenta, ajustable por mes en `card_statements`.
9. Nada se borra físicamente; todo cambio relevante queda en `audit_log`.
10. Una transferencia es mover dinero propio entre cuentas propias; pagarle a otra persona (Yape, transferencia) es un egreso.
11. Los montos se muestran con la moneda de su cuenta; los totales, con la moneda base del espacio.

---

## 8. Catálogo de errores de negocio

Cada error de negocio responde `application/problem+json` con un `code` estable; el frontend decide qué mostrar por el `code`, no por el texto.

| Código | HTTP | Cuándo |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Hay campos inválidos; `errors[]` lista cada campo. |
| `BAD_REQUEST` | 400 | El cuerpo o los parámetros están mal formados. |
| `WORKSPACE_HEADER_REQUIRED` | 400 | Falta la cabecera `X-Workspace-Id` en un endpoint de negocio. |
| `AUTH_TOKEN_INVALID` | 401 | JWT ausente, mal formado o vencido. |
| `AUTH_INVALID_CREDENTIALS` | 401 | Correo o contraseña incorrectos. |
| `AUTH_REFRESH_INVALID` | 401 | Refresh token inválido, vencido o ya usado (salvo repetir la última renovación en 60 s, ADR 0025). |
| `AUTH_ACCOUNT_DISABLED` | 403 | La cuenta de usuario está deshabilitada. |
| `NOT_A_MEMBER` | 403 | No perteneces al espacio indicado. |
| `ACCOUNT_LEAVING` | 403 | Pediste eliminar tu cuenta: solo puedes recuperarla, elegir quién se queda con tus espacios o descargar. |
| `ROLE_INSUFFICIENT` | 403 | Tu rol no permite esta acción. |
| `INVITATION_EMAIL_MISMATCH` | 403 | El correo de tu cuenta no es el de la invitación. |
| `EMAIL_NOT_VERIFIED` | 403 | Falta confirmar el correo de la cuenta. |
| `NOT_FOUND` | 404 | El recurso no existe en el espacio actual. |
| `TOKEN_INVALID_OR_EXPIRED` | 404 | Token de invitación o recuperación inexistente, vencido, usado o revocado. |
| `MEMBER_NOT_FOUND` | 404 | Esa persona no es miembro del espacio. |
| `AUTH_EMAIL_TAKEN` | 409 | Ya existe una cuenta con ese correo. |
| `ALREADY_MEMBER` | 409 | Esa persona ya es miembro del espacio. |
| `INVITATION_PENDING` | 409 | Ya hay una invitación pendiente para ese correo. |
| `DELETION_SCHEDULED` | 409 | No se puede invitar a un espacio que se va a eliminar o a cambiar de dueño. |
| `LAST_WORKSPACE` | 422 | Es tu único espacio: no se puede eliminar ni pasar. |
| `INVITATION_NOT_SENT` | 422 | No se pudo enviar la invitación a quedarse con un espacio. |
| `ACCOUNT_IN_USE` | 409 | La cuenta se usa en recurrentes, cuotas o metas activos. |
| `TRANSACTION_IN_USE` | 409 | El movimiento es la compra de un plan de cuotas. |
| `IDEMPOTENCY_KEY_REUSED` | 409 | La `Idempotency-Key` ya se usó con un cuerpo distinto. |
| `RATE_ALREADY_EXISTS` | 409 | Ya hay un tipo de cambio manual para ese par y día. |
| `PLAN_HAS_PAYMENTS` | 409 | El plan de cuotas ya tiene cuotas pagadas. |
| `INSTALLMENT_ALREADY_PAID` | 409 | La cuota ya está pagada. |
| `OCCURRENCE_NOT_PENDING` | 409 | Esa fecha de la regla ya se registró, o la regla cambió, está en pausa o terminó. |
| `PROJECT_HAS_PAYMENTS` | 409 | El proyecto tiene pagos registrados. |
| `AREA_NOT_EMPTY` | 409 | El área tiene trabajos. |
| `ITEM_HAS_PAYMENTS` | 409 | El trabajo tiene pagos. |
| `TRANSACTION_NOT_RESTORABLE` | 409 | El movimiento pertenece a una cuota, un aporte o una importación deshecha. |
| `IMPORT_INVALID_STATE` | 409 | El lote no está en el estado que exige la operación. |
| `CURRENT_PASSWORD_INCORRECT` | 422 | La contraseña actual no coincide. |
| `SPACE_DECISION_REQUIRED` | 422 | Falta elegir qué hacer con un espacio que tiene más miembros. |
| `NEW_OWNER_LEAVING` | 422 | La persona elegida también va a eliminar su cuenta. |
| `CANNOT_CHANGE_OWNER` | 422 | No se puede cambiar el rol del dueño. |
| `CANNOT_REMOVE_OWNER` | 422 | No se puede quitar al dueño. |
| `ACCOUNT_NAME_TAKEN` | 422 | Ya existe una cuenta con ese nombre. |
| `CARD_FIELDS_NOT_ALLOWED` | 422 | Campos de tarjeta en una cuenta que no es tarjeta. |
| `ACCOUNT_HAS_TRANSACTIONS` | 422 | No se puede cambiar la moneda ni el tipo de una cuenta con movimientos. |
| `NOT_A_CREDIT_CARD` | 422 | La operación exige una cuenta de tipo tarjeta de crédito. |
| `CATEGORY_NAME_TAKEN` | 422 | Ya existe una categoría con ese nombre. |
| `CATEGORY_KIND_MISMATCH` | 422 | La categoría no es del tipo del movimiento (o del padre). |
| `AMOUNT_MUST_BE_POSITIVE` | 422 | El monto debe ser mayor que cero. |
| `TRANSFER_SAME_ACCOUNT` | 422 | Una transferencia no puede tener la misma cuenta de origen y destino. |
| `TO_AMOUNT_REQUIRED` | 422 | Una transferencia entre monedas distintas exige `toAmount`. |
| `EXCHANGE_RATE_REQUIRED` | 422 | No hay tipo de cambio disponible para esa moneda. |
| `TRANSACTION_NOT_PLANNED` | 422 | Solo se pueden confirmar movimientos PLANNED. |
| `ITEM_NOT_IN_PROJECT` | 422 | El área o el trabajo no pertenece al proyecto. |
| `GOAL_NO_TARGET` | 422 | La meta no tiene monto objetivo. |
| `INVALID_RANGE` | 422 | La fecha final es anterior a la inicial. |
| `FILE_TYPE_NOT_ALLOWED` | 422 | Tipo de archivo no permitido. |
| `FILE_TOO_LARGE` | 422 | El archivo supera el tamaño máximo. |
| `AUTH_TOO_MANY_ATTEMPTS` | 429 | Demasiados intentos; espera un momento. |
| `INTERNAL_ERROR` | 500 | Error inesperado: indica el `requestId` al soporte. |
