# Backend (Spring Boot WebFlux, monolito modular hexagonal)

> Documento de la capa **BACK** del proyecto Finanzas Personales · versión 1.0 · estado: cierre de la fase 0.
> Es autosuficiente: trae las reglas de negocio y la arquitectura que esta capa necesita, el estado actual y lo pendiente. Índice general: `00-INDICE.md`.

## 1. Estado actual

- **Hecho (fase 0):** proyecto `finanzas-api` con Java 21, Spring Boot 4.1.3, Gradle (wrapper 9.1.0), springdoc 3.0.2, WebFlux + R2DBC + Flyway (JDBC solo para migrar) + Mail + Actuator + Validation. Módulos vacíos `identity`, `ledger`, `recurring`, `installments`, `projects`, `savings`, `reports`, `imports`, cada uno con las capas `api`, `domain`, `application/{port/in, port/out, service}`, `adapter/{in/web, out/persistence}` y un `package-info.java` que explica qué va ahí.
- **Código real hasta hoy:** `shared.domain` (`Money`, `WorkspaceId`, `DomainException`, `NotFoundException`, `BusinessRuleException`), `shared.web.GlobalExceptionHandler` (ProblemDetail), `bootstrap.ClockConfig`, `FinanzasApplication`. Pruebas: `MoneyTest` y `ArchitectureTest` (ArchUnit). `Dockerfile` multi-etapa. Configuración por variables de entorno en `application.yml`. ADR 0001 a 0003 en `docs/adr/`.
- **Verificado:** `Money` compila y se probó (3,400 en 6 cuotas = 566.67 × 5 + 566.65); migraciones y contrato validados (ver `01-BD.md` y `02-API.md`).
- **No verificado:** el build de Gradle y el arranque de Spring no se ejecutaron (el entorno de preparación no tenía acceso a Maven Central). Posible ajuste menor de dependencias, en particular `spring-boot-starter-flyway` (nombre de Spring Boot 4) y la versión de springdoc.
- **Pendiente:** todo lo funcional (fase 1 en adelante), seguridad JWT, adaptadores de correo, almacenamiento de archivos, jobs de recurrentes.

## 2. Cómo correr

```bash
# base de datos (ver 01-BD.md, sección 2)
docker run -d --name finanzas-postgres -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p 5432:5432 -v finanzas_pgdata:/var/lib/postgresql/data postgres:17
cd finanzas-api
./gradlew bootRun        # Windows: gradlew.bat bootRun
./gradlew test
```

Swagger UI: `http://localhost:8080/swagger-ui.html` · salud: `/actuator/health`. Variables: `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD`, `MAIL_FROM`, `FRONTEND_URL`.

## 3. Arquitectura

### 3.1 Monolito modular

Un solo backend desplegable, dividido en módulos con límites claros. Describe **cómo se despliega** (una unidad) y **cómo se separa el código** (módulos).

### 3.2 Arquitectura hexagonal (puertos y adaptadores) dentro de cada módulo

**Respuesta a la pregunta: sí.** Monolito modular y arquitectura hexagonal no compiten, se complementan: el monolito modular define los límites *entre* módulos; la hexagonal define la estructura *dentro* de cada uno. Si un módulo crece, se puede extraer a servicio porque ya tiene sus puertos definidos.

```
                 ┌───────────────────────────────────────────────┐
  HTTP / Jobs ──►│ adapter.in   (controllers, schedulers, listeners)│
                 └───────────────┬───────────────────────────────┘
                                 │ llama a
                 ┌───────────────▼───────────────────────────────┐
                 │ application                                    │
                 │  port.in  (casos de uso: interfaces)           │
                 │  service  (implementa los casos de uso)        │
                 │  port.out (repositorios, reloj, eventos...)    │
                 └───────────────┬───────────────────────────────┘
                                 │ usa
                 ┌───────────────▼───────────────────────────────┐
                 │ domain (entidades, value objects, reglas,      │
                 │         eventos de dominio) — Java puro        │
                 └───────────────────────────────────────────────┘
                                 ▲ implementan port.out
                 ┌───────────────┴───────────────────────────────┐
                 │ adapter.out (R2DBC, storage, reloj, email...)  │
                 └───────────────────────────────────────────────┘
```

**Regla de dependencia:** las flechas de código apuntan siempre hacia adentro. `domain` no importa nada de `application` ni de `adapter`. `application` no importa nada de `adapter`. Los adaptadores dependen de los puertos, nunca al revés.

### 3.3 Estructura de paquetes

```
com.tuapp
├── identity/      usuarios, login, workspaces, roles
├── ledger/        cuentas, categorías, transacciones (núcleo)
├── recurring/     gastos fijos automáticos
├── installments/  compras en cuotas y estados de cuenta de tarjeta
├── projects/      proyectos, áreas, trabajos
├── savings/       metas, aportes, proyecciones, ficha
├── reports/       lectura agregada (CQRS ligero)
├── imports/       CSV / Excel
├── shared/        kernel compartido mínimo: Money, WorkspaceId, errores base
└── bootstrap/     configuración Spring, seguridad, wiring

cada módulo:
ledger/
├── api/                    lo ÚNICO que otros módulos pueden usar (interfaces y eventos públicos)
├── domain/                 modelo y reglas (sin Spring, sin Reactor)
├── application/
│   ├── port/in/            RegisterTransactionUseCase, ...
│   ├── port/out/           TransactionRepository, AccountRepository, ...
│   └── service/            RegisterTransactionService, ...
└── adapter/
    ├── in/web/             controllers, DTOs, mappers
    └── out/persistence/    repositorios R2DBC, filas, mappers
```

### 3.4 Reglas entre módulos

- Un módulo solo usa el paquete `api` de otro. Nunca su `domain`, `application` ni `adapter`.
- Dependencias permitidas: `savings`, `projects`, `installments`, `recurring`, `reports`, `imports` → `ledger`. **`ledger` no depende de ninguno de ellos.**
- Para reaccionar a hechos se usan eventos (`TransactionPosted`, `InstallmentPaid`), no llamadas cruzadas.
- **Integridad vs acoplamiento:** `transactions` tiene columnas `project_id`, `project_item_id`. En BD llevan clave foránea (integridad), pero en el código `ledger` solo conoce un value object `ProjectRef(UUID)`. El monolito comparte BD por pragmatismo; el código sigue desacoplado.
- Estas reglas se **verifican con pruebas automáticas** (sección 11.8).

### 3.5 CQRS ligero para reportes

Las escrituras pasan por casos de uso con dominio rico. Las lecturas pesadas (reportes, calendario semanal, promedios) usan **puertos de consulta** con SQL directo y devuelven DTOs de lectura, sin reconstruir agregados. El módulo `reports` es de solo lectura y no necesita dominio rico.

### 3.6 Decisión sobre Reactor en la capa de aplicación

Los puertos y casos de uso devuelven `Mono`/`Flux` (WebFlux es el stack elegido). **`domain` permanece sin Reactor ni Spring**: las reglas son funciones y objetos síncronos y puros; la composición reactiva ocurre en `application`. Se documenta como ADR.

### 3.7 Stack

| Capa | Tecnología | Nota |
|---|---|---|
| Backend | Java 21, Spring Boot, WebFlux | Stack conocido |
| Datos | R2DBC + PostgreSQL | SQL explícito; `date_trunc`, JSONB, agregaciones |
| Migraciones | Flyway (con dependencia JDBC solo para migrar) | |
| Seguridad | Spring Security + JWT (access corto + refresh rotativo) | Login con Google más adelante |
| Archivos (fotos de metas) | Almacenamiento compatible con S3 (MinIO en local) o volumen | En BD solo se guarda la clave |
| Correo | Puerto `SendEmailPort` con adaptadores SMTP y de log; Mailpit en desarrollo (ver sección 4) |
| Frontend | Angular + PWA | Ver sección 12 |
| Despliegue | Docker Compose, VPS o Railway/Fly.io | HTTPS y backups obligatorios |

> **Nota honesta sobre WebFlux:** para una app personal es más de lo necesario y R2DBC no tiene ORM. Es una decisión consciente (stack conocido). Si hubiera fricción, Spring MVC con virtual threads es la alternativa; gracias a la arquitectura hexagonal el cambio quedaría contenido en los adaptadores y en los puertos.

### 3.8 Repositorios

| Repo | Contenido |
|---|---|
| `finanzas-api` | Backend (monolito modular hexagonal) |
| `finanzas-web` | Frontend Angular PWA |
| `finanzas-deploy` | Solo despliegue: `docker-compose.yml`, Nginx, `.env.example`, scripts de backup. Mantiene limpios los repos de código. Cada app (api y web) trae su propio `Dockerfile`; deploy solo usa las imágenes |

El contrato es la API, documentada con **OpenAPI** (`springdoc-openapi`). Angular genera sus clientes desde ese contrato.

---

## 4. Identidad, workspaces y roles

```
users(id, email, password_hash, name, created_at)
workspaces(
  id, name, base_currency,                      -- cualquier moneda ISO (PEN, USD, EUR...)
  timezone,                                     -- IANA, detectada al crear (ej. America/Lima)
  week_starts_on,                               -- MONDAY | SUNDAY
  card_accounting_mode,                         -- ON_PAYMENT (por defecto) | ON_PURCHASE
  created_at
)
memberships(user_id, workspace_id, role)       -- OWNER | EDITOR | VIEWER
refresh_tokens(id, user_id, token_hash, expires_at, revoked_at, replaced_by)
```

| Rol | Permisos |
|---|---|
| `OWNER` | Todo, incluida la gestión de miembros y borrar el workspace |
| `EDITOR` | Crear y editar movimientos, proyectos, metas, cuotas |
| `VIEWER` | Solo ver reportes y saldos |

### Cuentas de usuario y espacios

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

**Flujo de recuperar contraseña:** pedir enlace con el correo → respuesta siempre genérica ("si el correo existe, te llegará un enlace") para no revelar qué correos están registrados → enlace de un solo uso (caduca en 1 hora) → nueva contraseña → se revocan todos los refresh tokens. Dentro de Ajustes también hay "Cambiar contraseña" (pide la actual).

**Alta de cuenta y primer uso:** crear cuenta → se crea el usuario y su espacio → configuración inicial única (nombre del espacio, moneda base, zona horaria detectada, criterio de tarjetas, primera cuenta).

**Zona horaria:** el navegador la detecta (`Intl.DateTimeFormat().resolvedOptions().timeZone`) y se propone al crear el espacio, editable. No cambia sola: si luego se abre desde otra zona, la app pregunta si se quiere cambiar la del espacio, para no alterar los límites de semana y mes de datos existentes.

### Envío de correos (invitaciones y recuperación de contraseña)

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

## 5. Reglas de dominio

1. Un movimiento = un registro; las vistas son consultas.
2. **Criterio de tarjetas** (opción del espacio, por defecto `ON_PAYMENT`): *al pagar* — las compras con tarjeta se ven en Semana pero no suman al balance del mes, y el pago de la tarjeta suma como egreso; *al comprar* — la compra suma el día que se hace y el pago de la tarjeta es transferencia (no suma). Se usa una sola de las dos formas para no contar doble. Los reportes excluyen siempre los demás movimientos entre cuentas propias (aportes a ahorro, pagos de cuotas en modo "al comprar"). En modo "al pagar" se agrega la vista "Compras con tarjeta por categoría" para no perder el detalle.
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

### Reglas derivadas que viven en el dominio

Un proyecto es cualquier cosa con presupuesto, trabajos y pagos: una obra de construcción, una compra grande, un evento. En la interfaz se llama **Proyectos**.

```
projects(
  id, workspace_id, name,
  status,                       -- IDEA | PLANNED | IN_PROGRESS | DONE | CANCELLED
  budget_total NULL,            -- estimado global manual (opcional)
  location NULL, responsible NULL            -- responsable o proveedor (opcional, genérico), start_date NULL, end_date NULL, note NULL
)

project_areas(id, project_id, name, sort_order)                  -- opcional (cocina, sala)

project_items(                                                    -- opcional ("trabajos")
  id, project_id, area_id NULL, name, budget_amount,
  start_date NULL, end_date NULL, sort_order
)
```

Pagos y cronograma de pagos: **no hay tabla aparte**.
- Un pago real es una transacción `POSTED` con `project_id` y, si se quiere, `project_item_id`.
- Un pago acordado a futuro ("4 pagos de S/ 500") son transacciones `PLANNED` con su fecha esperada. "Pago 3 de 4" se deriva del orden por fecha.
- Un pago puede ir solo a el proyecto (sin trabajo) y también cuenta.

Reglas derivadas (se calculan):

| Dato | Regla |
|---|---|
| Pagado de un trabajo | suma de egresos `POSTED` con ese `project_item_id` |
| Estado de un trabajo | 0 → Pendiente · menor al presupuesto → Adelanto · igual o mayor → Pagado (si excede, marca "sobre presupuesto") |
| Presupuesto de el proyecto | si hay trabajos: suma de sus presupuestos; si no: `budget_total` manual; si no: sin presupuesto |
| Pagado de el proyecto | suma de egresos `POSTED` con ese `project_id` (con o sin trabajo) |
| Falta pagar | presupuesto − pagado (solo si hay presupuesto) |
| Duración | de `start_date` a `end_date`, o del primer al último trabajo con fechas |

Sin duplicados: registrar desde Proyectos, desde Semana o desde el registro rápido crea el **mismo** tipo de movimiento. La interfaz avisa si ya existe uno con igual monto, fecha y cuenta.

```
savings_goals(
  id, workspace_id, name,
  status,                       -- IDEA | ACTIVE | PAUSED | ACHIEVED | CANCELLED
  target_amount NULL, currency,
  target_date NULL, date_precision NULL,       -- MONTH | DAY ("julio 2027")
  planned_monthly NULL, expected_return_rate NULL,
  linked_account_id NULL, priority,
  -- ficha (todo opcional)
  destination NULL, duration_label NULL, motivation_quote NULL,
  cover_asset_id NULL, notes NULL,
  achieved_at
)

goal_places(id, goal_id, name, note, estimated_cost NULL, visited, sort_order)   -- lugares por visitar
goal_items(id, goal_id, name, amount, sort_order)                                  -- presupuesto por rubros
assets(id, workspace_id, kind, storage_key, mime, size_bytes, created_at)

savings_contributions(
  id, goal_id, workspace_id, date, amount,     -- positivo = aporte, negativo = retiro
  transaction_id NULL, note, created_by, created_at, deleted_at
)
```

Reglas:
- Si existen `goal_items`, `target_amount` **se calcula** como su suma. Si no, vale el monto manual. Sin ninguno, la meta es una "idea" sin proyección.
- Aporte **vinculado** (hay `TRANSFER` real a la cuenta de ahorro) o **solo seguimiento** (sin mover saldos). Ambos modos soportados. Un aporte nunca es un gasto.
- `goal_places.estimated_cost` puede alimentar el rubro "Paseos"; es informativo, no obliga a que cuadre.

Cálculos (siempre derivados):

| Dato | Fórmula |
|---|---|
| Ahorrado | suma de aportes |
| Falta | `target_amount − ahorrado` |
| Avance % | `ahorrado / target_amount` |
| Meses restantes (aporte `m`) | `ceil(falta / m)` |
| Fecha estimada | hoy + meses restantes |
| Aporte necesario (hay fecha) | `falta / meses_hasta_fecha` |
| Opciones por plazo | para 1, 2, 3, 5, 7, 10 y 15 años: `falta / (años × 12)`; marca "alcanzable" si es ≤ al promedio real de aporte |
| Plazo libre | el usuario escribe N años y se calcula `falta / (N × 12)` |
| Promedio real | promedio de aportes de los últimos N meses |
| Con rendimiento `r` | `i = (1+r)^(1/12) − 1` y fórmula de anualidad; si `r = 0`, fórmulas simples |

```
installment_plans(
  id, workspace_id, card_account_id, description,
  purchase_transaction_id NULL,
  principal_amount, installments_count,
  interest_type,                -- NONE | RATE
  annual_rate NULL, first_due_date, status   -- ACTIVE | DONE
)

installments(
  id, plan_id, number, due_date,
  estimated_amount, actual_amount NULL,
  payment_transaction_id NULL,
  status                        -- PENDING | PAID | SKIPPED
)
```

Reglas:
- La compra se registra **una vez** como egreso el día que se hace (con su categoría).
- Cada cuota es un pago planificado a la tarjeta (`TRANSFER`), no un gasto nuevo.
- Los montos son **estimados**: al pagar se anota el real. Si el real supera la parte de capital, la diferencia (interés, desgravamen, comisión) se registra como egreso en la categoría "Intereses y comisiones".
- Generación del cronograma: `estimated = principal / n` redondeado a 2 decimales; **la última cuota absorbe el resto** (ej. 3,400 en 6: 566.67 × 5 + 566.65). Con interés, se usa la fórmula de cuota fija.
- Deuda de tarjeta = compras − pagos. "Dentro de cuotas" = capital pendiente de planes activos. "Consumo del ciclo" = deuda − dentro de cuotas.
- Las cuotas pendientes alimentan "compromisos próximos" en Reportes.

## 6. Casos de uso por pantalla (a implementar)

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

El contrato HTTP de cada caso de uso está en `02-API.md`; las tablas, en `01-BD.md`.

## 11. Buenas prácticas de backend (nivel senior)

### 11.1 SOLID aplicado

| Principio | Cómo se aplica aquí |
|---|---|
| **S**: responsabilidad única | Un caso de uso por clase (`RegisterTransactionService`, `PayInstallmentService`). El job de recurrentes no valida movimientos: llama al caso de uso |
| **O**: abierto/cerrado | Nuevas estrategias sin modificar las existentes: `ProjectionStrategy` (simple, con rendimiento), `ImportParser` por formato, `InterestStrategy` de cuotas |
| **L**: sustitución de Liskov | Cualquier implementación de un puerto (R2DBC, en memoria para pruebas) es intercambiable sin que el caso de uso lo note |
| **I**: segregación de interfaces | Puertos pequeños y específicos: `LoadTransactionPort` y `SaveTransactionPort`; consultas de reportes en puertos aparte |
| **D**: inversión de dependencias | `application` depende de puertos (interfaces); los adaptadores los implementan; Spring cablea en `bootstrap` |

### 11.2 Patrones de diseño (usar cuando aporten)

| Patrón | Dónde |
|---|---|
| Hexagonal (puertos y adaptadores) | Estructura de cada módulo |
| Value Object | `Money`, `WorkspaceId`, `DateRange`, `Percentage`, `ProjectRef` |
| Fábricas con invariantes | `Transaction.expense(...)`, `Transaction.transfer(...)` validan reglas al construir |
| Repository (puerto) | Acceso a agregados, siempre con `WorkspaceId` |
| Strategy | Proyección de metas, cálculo de cuotas e interés, parsers de importación |
| Domain Events / Observer | `TransactionPosted`, `InstallmentPaid`, `GoalAchieved` |
| Specification / Query Object | Filtros de movimientos |
| Template Method | Pipeline de importación (leer → validar → mapear → deduplicar) |
| Adapter / ACL | Formatos CSV de bancos traducidos a un modelo interno |
| CQRS ligero | Escritura con dominio rico; lectura con SQL directo |
| Unit of Work | `TransactionalOperator` en la capa de aplicación |

Regla anti sobre-ingeniería: no crear una abstracción hasta tener dos casos reales que la justifiquen.

### 11.3 Dominio rico

La lógica vive en el dominio, no en servicios anémicos ni en controladores. Ejemplos de reglas puras y probadas aisladamente: estado de un trabajo según lo pagado, generación del cronograma de cuotas (la última absorbe el resto), proyecciones de metas, invariantes de transferencias, cálculo de saldo.

`Money` encapsula `BigDecimal` + moneda, rechaza operaciones entre monedas distintas y centraliza el redondeo (`HALF_UP`, 2 decimales). Nada de `BigDecimal` suelto en el dominio.

### 11.4 Esqueleto de referencia

```java
// application/port/in
public interface RegisterTransactionUseCase {
    Mono<TransactionId> register(RegisterTransactionCommand command);
}

// application/port/out
public interface SaveTransactionPort {
    Mono<Transaction> save(Transaction transaction);
}
public interface LoadAccountPort {
    Mono<Account> load(WorkspaceId workspaceId, AccountId accountId);
}

// application/service
// la transacción se aplica con TransactionalOperator al cablear el servicio (bootstrap)
class RegisterTransactionService implements RegisterTransactionUseCase {
    private final LoadAccountPort accounts;
    private final SaveTransactionPort transactions;
    private final DomainEventPublisher events;
    private final Clock clock;

    public Mono<TransactionId> register(RegisterTransactionCommand c) {
        return accounts.load(c.workspaceId(), c.accountId())
            .map(account -> Transaction.expense(c.workspaceId(), account, c.money(), c.date(), clock))
            .flatMap(transactions::save)
            .doOnNext(t -> events.publish(new TransactionPosted(t.id())))
            .map(Transaction::id);
    }
}
```

### 11.5 Programación reactiva (WebFlux/R2DBC)

- Nunca bloquear el hilo reactivo (`block()`, I/O bloqueante). Si hay trabajo bloqueante (Flyway, hashing pesado), aislarlo con `Schedulers.boundedElastic()`.
- Transacciones con `TransactionalOperator` en la capa de aplicación, no en controladores ni dominio.
- Propagar contexto (id de correlación, usuario, workspace) con el `Context` de Reactor.
- Manejar errores con un `@RestControllerAdvice` que traduzca excepciones de dominio a `ProblemDetail` (404, 409, 422).
- Paginación por cursor y `limit` máximo; nunca devolver colecciones sin tope.
- Reintentos solo en operaciones idempotentes.

### 11.6 Base de datos

Flyway con migraciones inmutables (`V1__...`, `V2__...`); restricciones `CHECK`/FK/`UNIQUE` como segunda línea de defensa del dominio; `NUMERIC(14,2)`; `timestamptz`; índices del 5.10 revisados con `EXPLAIN`; bloqueo optimista con `version`; borrado lógico con índices parciales.

### 11.7 Seguridad

- Contraseñas con Argon2id (o BCrypt con costo alto). Nunca en logs.
- Tokens de invitación y de recuperación: de un solo uso, con caducidad, guardados como hash; respuesta genérica al pedir recuperación (sin revelar qué correos existen); al cambiar la contraseña se revocan los refresh tokens. Los correos salen por un puerto con adaptador (Mailpit en desarrollo). Los tokens viajan siempre en el cuerpo (nunca en la ruta ni en la query) y los enlaces los llevan en el fragmento `#`.
- JWT de acceso corto (≈15 min) y refresh con rotación, guardado como hash y revocable.
- Limitar intentos de login (rate limiting) y bloqueo temporal.
- Autorización por rol y por workspace en cada caso de uso, no solo en el controlador.
- Validación de entrada con Bean Validation en el borde y reglas en el dominio.
- CORS restringido, cabeceras de seguridad, HTTPS siempre, secretos en variables de entorno.
- Subida de archivos: validar tipo y tamaño, nombres generados, almacenamiento fuera del webroot.
- Dependencias escaneadas (Dependabot/OWASP Dependency-Check). Referencia: OWASP ASVS.

### 11.8 Pruebas

| Nivel | Qué | Herramientas |
|---|---|---|
| Unitarias de dominio | Reglas puras, `Money`, cronograma de cuotas, proyecciones | JUnit 5, AssertJ; jqwik para propiedades (la suma de cuotas siempre iguala el principal) |
| Casos de uso | Con adaptadores en memoria (fakes) y `StepVerifier` | Reactor Test |
| Adaptadores | Repositorios contra PostgreSQL real | Testcontainers |
| Web | Contratos y seguridad por rol | `WebTestClient`, validación del OpenAPI |
| **Arquitectura** | Que nadie rompa las reglas hexagonales ni los límites de módulos | ArchUnit (y opcionalmente la verificación de Spring Modulith) |
| Aislamiento de workspace | Usuario A nunca ve datos de B | Prueba por módulo |
| E2E | Flujos críticos en móvil y escritorio | Playwright |

Reglas de arquitectura verificadas en CI, por ejemplo:

```java
@ArchTest
static final ArchRule domain_is_pure =
    noClasses().that().resideInAPackage("..domain..")
        .should().dependOnClassesThat().resideInAnyPackage(
            "..application..", "..adapter..", "org.springframework..", "reactor..");

@ArchTest
static final ArchRule application_does_not_know_adapters =
    noClasses().that().resideInAPackage("..application..")
        .should().dependOnClassesThat().resideInAPackage("..adapter..");
```

Y otra que impide que un módulo use el `domain` o `adapter` de otro. Meta de calidad: el dominio con cobertura alta y con pruebas que verifican comportamiento, no solo líneas.

### 11.9 Observabilidad y operación

Logs con el `requestId` (X-Request-Id) en cada línea mediante MDC y propagación de contexto de Reactor; una línea de acceso por petición; nunca registrar contraseñas, tokens ni cuerpos completos. Actuator (`/health`, `/info`); métricas con Micrometer; manejo centralizado de errores (con `requestId`); configuración 12-factor.

### 11.10 Convenciones

Java 21 (records para DTOs y value objects, `sealed` donde modele estados); sin `null` en APIs públicas (usar `Optional` o tipos del dominio); inmutabilidad por defecto; paquetes por módulo y capa; commits convencionales; decisiones importantes registradas como **ADR** en `docs/adr/` (monolito modular, hexagonal, Reactor en application, dinero como `Money`, transacciones de pago de tarjeta como `TRANSFER`).

---

## 13. Calidad, entrega y despliegue

- **Definition of Done** de cada historia: pruebas de dominio y de caso de uso, prueba de adaptador si toca BD, reglas ArchUnit en verde, OpenAPI actualizado, cliente regenerado, responsive y accesibilidad revisados, migración Flyway incluida.
- **CI** (GitHub Actions o similar): compilar, pruebas, ArchUnit, lint, escaneo de dependencias, construcción de imágenes Docker.
- **Docker:** imágenes multi-etapa, usuario no root, `healthcheck`; `docker-compose` con Postgres, API, web y MinIO.
- **Entornos:** local (compose), producción (VPS o Railway/Fly.io con HTTPS).
- **Backups:** `pg_dump` diario automático, copia fuera del servidor y **prueba periódica de restauración**. Son datos financieros.
- **Configuración y secretos** por variables de entorno; `.env.example` sin valores reales.
- **Migraciones** inmutables; los cambios destructivos se hacen en dos pasos (agregar, migrar datos, luego quitar).

---

## 14. Decisiones tomadas (registro)

| Tema | Decisión |
|---|---|
| Estilo arquitectónico | Monolito modular con arquitectura hexagonal por módulo |
| Repos | Tres repos separados (api, web, deploy) |
| Frontend | Angular PWA, mobile-first |
| Reactor en `application` | Sí; `domain` sin Reactor ni Spring |
| Tarjetas | Corte y pago por defecto en la cuenta, ajustables por mes (`card_statements`) |
| Pago de tarjeta | Se registra como transferencia; no hay integración con bancos; enlace opcional `payment_url` |
| Pagos pendientes | `status = PLANNED` en la transacción |
| Aportes a metas | Vinculados o solo seguimiento |
| Cuotas | Compra como egreso único; cuotas como transferencias planificadas; real vs estimado; diferencia como "Intereses y comisiones" |
| Proyectos | Proyecto → áreas → trabajos; pagos como transacciones; estado derivado; todo opcional |
| Metas | Ficha, lugares y rubros opcionales; plazos sugeridos y plazo libre |
| Detalle | Nunca obligatorio; estado `IDEA` para proyectos y metas |
| Líneas de transacción (dividir un gasto en varias categorías) | Fuera de v1; se agrega después si hace falta |
| Tipo de cambio por fecha | Fuera de v1; `to_amount` manual en transferencias entre monedas |
| WebFlux vs MVC con virtual threads | WebFlux; reevaluable gracias a la hexagonal |
| Base de datos | PostgreSQL (driver R2DBC más probado con Spring, `date_trunc`, índices parciales, JSONB) |
| Repositorios | Tres: `api`, `web`, `deploy` |
| Tarjetas en el balance | Configurable por espacio; por defecto "al pagar" |
| Zona horaria y semana | Configurables por espacio; zona detectada al crear, sin cambio automático |
| Monedas | Moneda base y moneda por cuenta; tipo de cambio editable por movimiento con equivalente guardado; símbolo según la moneda |
| Espacios y roles | Cada persona con su espacio propio; Dueño, Editor, Visualizador; sin administrador global con acceso a finanzas |
| Invitaciones | Por correo, enlace de un solo uso; si no hay cuenta se crea al aceptar |
| Contraseñas | Recuperación por correo con respuesta genérica; cambio dentro de Ajustes |
| Correo | Puerto con adaptador (SMTP o proveedor); Mailpit en desarrollo; para la demo, SMTP de Gmail u Outlook o plan gratis de un proveedor |
| Nombres de cuentas | Libres; sin cuentas por defecto; el tipo es solo una etiqueta de comportamiento |
| Nombre del módulo | "Proyectos" (antes "Obras"), en toda la interfaz |
| Módulos por espacio | Mismos módulos en todos los espacios, activables o desactivables en Ajustes; datos independientes sin transferencias entre espacios |
| Invitaciones | Por correo, por WhatsApp (enlace `wa.me`) o con enlace copiable |

---

## 15. Fases de implementación

| Fase | Contenido |
|---|---|
| **0** | Repos, CI, Docker Compose, esqueleto hexagonal con reglas ArchUnit, Flyway V1 **Entregada:** cascarón Spring Boot WebFlux con Gradle, migraciones Flyway V1 a V8, contrato OpenAPI y Docker (ver `finanzas-fase0.zip`) |
| **1** | Identidad (registro, login, recuperar contraseña, configuración inicial), espacio, cuentas, categorías, transacciones con monedas, Resumen y Semana, saldos |
| **2** | Registro rápido móvil (PWA, sin conexión), recurrentes, pagos `PLANNED` |
| **3** | Tarjetas (estados de cuenta) y compras en cuotas |
| **4** | Proyectos: creación mínima, luego áreas, trabajos, fechas y pagos acordados |
| **5** | Metas: creación mínima, aportes, proyección, simulador, plazos; luego ficha, lugares y rubros |
| **6** | Reportes y exportación CSV |
| **7** | Presupuestos por categoría e importación CSV |
| **8** | Invitaciones por correo, cambio de espacio, roles, auditoría visible, endurecimiento y pulido |

El `workspace_id` y la estructura de roles existen desde la fase 1 aunque las invitaciones lleguen en la fase 8.

---

## 16. Próximos pasos (fase 1)

1. Seguridad: registro, login, JWT con refresh rotativo, recuperación de contraseña, cambio de contraseña (puerto `SendEmailPort` con adaptadores SMTP y de log).
2. Espacios: crear, ajustes, cambio de espacio, resolución de `X-Workspace-Id` contra membresías, roles.
3. `ledger`: cuentas, categorías (con categorías iniciales al crear un espacio), transacciones con monedas y tipo de cambio, idempotencia.
4. Reportes mínimos: Resumen mensual, Semana, saldos por cuenta.
5. Para cada endpoint: caso de uso en `port.in`, puertos en `port.out`, dominio con pruebas, adaptador web contra el contrato y repositorio R2DBC (siempre con `WorkspaceId`); pruebas de adaptadores con Testcontainers (agregar la dependencia entonces).
6. Primer build de Gradle: confirmar dependencias y corregir lo que haga falta.
