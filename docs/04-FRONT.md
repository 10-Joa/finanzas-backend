# Frontend (Angular PWA, mobile-first)

> Documento de la capa **FRONT** del proyecto Finanzas Personales · versión 1.0 · estado: cierre de la fase 0.
> Es autosuficiente: trae las reglas de negocio y la arquitectura que esta capa necesita, el estado actual y lo pendiente. Índice general: `00-INDICE.md`.

## 1. Estado actual

- **Hecho:** el **diseño visual** completo, como canvas navegable: https://claude.ai/artifact/TMDvXHitrpQAwcAWptof5y (41 pantallas). Documento técnico de apoyo (resumen de decisiones): https://claude.ai/artifact/9S1K7rUAGrFwjWQZpXeGUx.
- **El código está en `finanzas-web`** (https://github.com/10-Joa/finanzas-web), con la base, el acceso, los espacios, las cuentas, las categorías, los movimientos, la Semana, el Resumen, las cuotas, los fijos, los proyectos, las metas, los reportes, los presupuestos, la importación y el historial hechos (pasos F0 a F9). Sus convenciones, su plan y sus decisiones están en su carpeta `docs/`; este documento sigue siendo la referencia de pantallas, reglas y uso del API.
- **Contrato con el backend:** `openapi.yaml` (ver `02-API.md`). El cliente HTTP y los tipos se generan desde ahí; no se escriben a mano.
- Los datos de los mockups son **de ejemplo** (soles, "Mi efectivo", Remodelación casa, Viaje a Cusco). Los símbolos de moneda del producto real salen de la configuración del espacio.

## 2. Principios de experiencia (obligatorios al implementar)

1. **Detalle nunca obligatorio.** Un proyecto o una meta se crea solo con el nombre; todo lo demás se agrega con botones "+ Agregar" cuando el usuario quiera. Estado `Idea` para ambos. Cada módulo vacío muestra un estado vacío que invita a empezar (pantalla "Estados vacíos").
2. **Un registro, varias vistas.** Un pago de proyecto, un aporte o una cuota es el mismo movimiento que se ve en Semana, Resumen y Reportes. La interfaz avisa si ya existe un movimiento con igual monto, fecha y cuenta.
3. **Nombres libres.** El usuario nombra sus cuentas; no hay cuentas predeterminadas ("Caja" no es un valor del sistema). El tipo de cuenta (efectivo, ahorro, tarjeta o uno propio) solo activa campos (por ejemplo corte y pago en tarjetas).
4. **Moneda configurable.** Montos con el símbolo de la moneda de su cuenta y totales con la moneda base del espacio; nunca textos fijos como "S/". Si la cuenta está en otra moneda, se muestra tipo de cambio editable (prellenado con el último usado) y el equivalente.
5. **Vocabulario:** el módulo se llama **Proyectos** (no "Obras"); el botón principal es **+ Nuevo movimiento** en todas partes; "Dueño, Editor, Visualizador" para los roles; "Responsable" (genérico, no "maestro").
6. **Móvil primero.** El registro rápido debe tomar pocos toques y funcionar sin conexión.
7. **Módulos por espacio:** el menú muestra solo los módulos activos del espacio (Resumen, Semana y Cuentas siempre; Cuotas, Metas de ahorro, Proyectos y Reportes configurables en Ajustes).

## 3. Inventario de pantallas

**Escritorio (página completa):** Ajustes (workspace y miembros), Crear proyecto o meta (mínimo), Cuentas, Cuotas, Ficha de meta (viaje), Metas de ahorro, Proyectos, Reportes, Resumen, Semana.

**Diálogos (escritorio):** Agregar aporte a meta, Cambiar contraseña, Cambiar de espacio, Editar ficha de meta, Editar movimiento, Estado de cuenta de tarjeta, Invitar miembro, Nueva compra en cuotas, Nueva cuenta, Nuevo movimiento (web), Nuevo pago de proyecto.

**Móvil (390 × 844):** Aceptar invitación (móvil), Configuración inicial (móvil), Crear cuenta (móvil), Cuentas (móvil), Cuotas móvil, Estados vacíos, Ficha de meta móvil, Invitación sin cuenta, Login (móvil), Metas (móvil), Nueva contraseña, Nuevo proyecto móvil, Proyecto detalle móvil, Proyectos móvil, Recuperar contraseña, Registro rápido (móvil), Reportes móvil, Resumen (móvil), Revisa tu correo, Semana (móvil).

Los mockups están en el canvas de diseño "Finanzas: diseño de pantallas". Los datos son de ejemplo; los símbolos de moneda se adaptan a la configuración.

| Grupo | Pantallas |
|---|---|
| Acceso (móvil) | Login, Crear cuenta, Recuperar contraseña, Revisa tu correo, Nueva contraseña, Configuración inicial, Aceptar invitación, Invitación sin cuenta |
| Resumen y semana | Resumen (web y móvil), Semana (web y agenda móvil), Nuevo movimiento (web), Registro rápido (móvil), Editar movimiento |
| Cuentas y tarjetas | Cuentas (web y móvil), Nueva cuenta, Estado de cuenta de tarjeta |
| Cuotas | Cuotas (web y móvil), Nueva compra en cuotas |
| Metas | Metas (web y móvil), Ficha de meta (web y móvil), Agregar aporte, Editar ficha |
| Proyectos | Proyectos (web, lista y detalle móvil), Nuevo pago de proyecto, Crear proyecto o meta (web y móvil) |
| Reportes | Reportes (web y móvil) |
| Espacios y ajustes | Ajustes, Invitar miembro, Cambiar de espacio, Cambiar contraseña |
| Transversal | Estados vacíos (primera vez) |

## 4. Pantallas y casos de uso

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

## 5. Tokens de diseño (tomados del canvas)

| Token | Valor |
|---|---|
| Fondo de página | `#F6F7F5` |
| Superficie (tarjetas) | `#FFFFFF`, borde `#E3E7E4` |
| Texto | `#14201C`; secundario `#5B6560` |
| Primario (botones, barras, selección) | `#0F7B5F`; sobre claro `#0B5F49`; fondo suave `#E4F2EC` |
| Ingreso (texto) | `#0B7A5A` |
| Egreso y acento de alerta | `#B93C0B` |
| Borde de campos | `#D5DBD7` |
| Tipografía | Inter (400, 600, 700) |
| Tamaños | base 14 px; h1 22 px (20 en móvil); h2 15 px; KPI 26 px (20–22 en móvil) |
| Forma | radio 8 px en controles, 12 px en tarjetas |
| Objetivo táctil | mínimo 44 px |
| Layout escritorio | barra lateral de 200 px; contenido con padding 24 × 28 |
| Layout móvil | barra inferior de 68 px con botón "+" central de 52 px; contenido con padding 16 |

Estados no solo por color: siempre texto o ícono además del verde y el naranja. Modo claro y oscuro con variables CSS (el canvas solo muestra el claro).

## 12. Buenas prácticas de frontend y responsive

### 12.1 Arquitectura del frontend (Angular)

- Angular estable más reciente, **componentes standalone**, **signals**, nuevo control de flujo (`@if`, `@for`) y `ChangeDetectionStrategy.OnPush` en todo.
- Estructura por funcionalidades con carga diferida (lazy) por ruta:

```
src/app
├── core/       auth, interceptores, guards, layout, configuración
├── shared/     UI reutilizable (tarjeta, tabla responsive, input de dinero), pipes, api/ (cliente generado)
└── features/
    ├── summary/  week/  accounts/  installments/
    ├── goals/    projects/  reports/  quick-entry/
```

- Componentes **contenedores** (obtienen datos, manejan estado) y **presentacionales** (solo `input()`/`output()`, sin servicios).
- Estado local con signals y servicios por funcionalidad; NgRx SignalStore solo si el estado se vuelve compartido y complejo.
- Cliente HTTP **generado desde OpenAPI**; nunca tipos escritos a mano que puedan desincronizarse.
- Interceptores: token, errores (`ProblemDetail`), indicador de carga, reintento solo en lecturas.
- Guards por rol (`VIEWER` no ve acciones de edición; la interfaz oculta y el backend impone).
- Formularios reactivos **tipados**; validación visible y accesible.
- TypeScript `strict`, ESLint y Prettier, presupuestos de tamaño de bundle en CI.
- Dinero y fechas con `Intl` y `LOCALE_ID`; la moneda sale del espacio (símbolo y formato de cada moneda); nunca concatenar texto manual para montos. La zona horaria se detecta con `Intl` y se propone al crear el espacio.

### 12.2 Responsive (mobile-first)

Se diseña primero para 360 px y se amplía.

| Rango | Navegación | Contenido |
|---|---|---|
| < 768 px (móvil) | Barra inferior con botón central "+" para registro rápido | Una columna; KPIs en 2×2; tablas pasan a lista de tarjetas |
| 768–1023 px (tablet) | Riel lateral compacto | Dos columnas donde convenga |
| ≥ 1024 px (escritorio) | Barra lateral completa | Rejillas multicolumna como en los mockups |

Comportamiento por pantalla:

| Pantalla | Escritorio | Móvil |
|---|---|---|
| Resumen | Tarjetas en rejilla | Tarjetas apiladas, KPIs 2×2 |
| Semana | 7 columnas | Agenda: lista por día con encabezados fijos |
| Metas y Proyectos | Maestro-detalle (lista + detalle) | Lista → detalle en rutas separadas |
| Cuentas, Cuotas, tablas | Tabla | Lista de tarjetas con los datos clave |
| Registro rápido | Diálogo | Hoja a pantalla completa, teclado numérico, botón Guardar siempre visible |
| Reportes | Gráficos en rejilla | Un gráfico por vez; tablas con scroll dentro de su contenedor |

Reglas transversales:
- Rejillas con CSS Grid/Flex y unidades relativas; `container queries` para componentes que se adaptan a su contenedor.
- **Objetivos táctiles ≥ 44 px**; respetar *safe areas* en móviles con muesca.
- La página nunca desplaza de lado; solo los contenedores de tablas anchas.
- Modo claro y oscuro con **design tokens** (variables CSS).
- Imágenes con tamaños responsivos y carga diferida (fotos de metas).
- Pruebas visuales y E2E en al menos un viewport móvil y uno de escritorio.

### 12.3 Accesibilidad

WCAG 2.2 AA: contraste de texto 4.5:1, estados con algo más que el color (texto o ícono además del naranja/verde), foco visible, `label` en todos los campos, `aria-label` en botones de solo ícono, navegación completa con teclado, anuncios para lectores de pantalla en cambios importantes (guardado, errores).

### 12.4 PWA y modo sin conexión

- Instalable en el celular (service worker de Angular).
- El **registro rápido funciona sin conexión**: se guarda en una cola local (IndexedDB) y se envía al volver la red usando `Idempotency-Key`, para no duplicar.
- Caché de lectura de lo reciente; indicador visible de "sin conexión / sincronizando".

### 12.5 Rendimiento

Carga diferida por ruta y `@defer` para gráficos; listas con `track`; paginación por cursor; presupuesto de bundle; imágenes optimizadas; objetivo de buen rendimiento en móvil de gama media.

### 12.6 Pruebas de frontend

Pruebas de componentes con Testing Library (Vitest o Jest), pruebas de servicios y guards, y E2E con Playwright para: login, registrar gasto, registrar pago de proyecto, crear meta mínima, ver reporte.

---

## 7. Integración con el API

- Cliente generado desde `openapi.yaml` (por ejemplo openapi-generator o ng-openapi-gen) en `shared/api`; se regenera cuando cambia el contrato.
- Interceptores: `Authorization`; `X-Workspace-Id` con el espacio activo (selector "Cambiar de espacio"); errores `application/problem+json` mostrados en el campo o el mensaje correspondiente; reintento solo en lecturas. `X-Request-Id`: un UUID por petición (`crypto.randomUUID()`); si una petición falla, el mensaje de error muestra el `requestId` como "código de soporte".
- Roles: ocultar acciones de edición para Visualizador y de administración para quien no es Dueño; el backend siempre vuelve a validar.
- **Sesión:** al registrarse la persona ya queda con sesión (la respuesta trae los tokens y `user`): se entra a la app sin pasar por el login. Al abrir la app con tokens guardados se llama a `GET /me` y `GET /workspaces`. Si se inicia sesión estando ya con una sesión abierta en el mismo navegador, primero se llama a `POST /auth/logout` con el refresh token anterior para no dejar sesiones huérfanas. Cada dispositivo tiene su propia sesión. Si la respuesta de `POST /auth/refresh` se pierde, se puede repetir con el mismo token durante 60 segundos; pasado ese tiempo, o si el token nuevo ya se usó, se cierran todas las sesiones.
- Registro rápido sin conexión: cola local (IndexedDB) y envío con `Idempotency-Key` al volver la red.
- Zona horaria: se detecta con `Intl.DateTimeFormat().resolvedOptions().timeZone` y se propone al crear el espacio; si luego se abre desde otra zona, se pregunta (no cambia sola).
- Invitaciones: el enlace lleva el token en el fragmento (`/invitations#token=...`); el frontend lo lee, lo envía en el cuerpo de `POST /invitations/preview|accept|decline` y limpia la URL con `history.replaceState`. Si no hay cuenta, el registro trae el correo fijado; aceptar exige sesión con el mismo correo.
- Compartir invitación: el diálogo «Invitar» ofrece correo, WhatsApp o copiar enlace. «Enviar por correo» llama a `POST /workspaces/{id}/invitations` normal; «WhatsApp» y «Copiar enlace» lo llaman con `sendEmail: false` (la invitación se crea sin enviar correo) y usan el `link` de la respuesta. WhatsApp abre `https://wa.me/?text=<mensaje con el enlace>`. El enlace solo viene al crear la invitación.
- `GET /me/invitations` es informativo: sirve para avisar «tienes una invitación pendiente, abre el enlace que te enviaron». No trae token ni `id`, así que la invitación se acepta o rechaza siempre con el enlace.

## 8. Reglas de negocio (todas las capas)

1. Un movimiento = un registro; las vistas son consultas.
2. **Criterio de tarjetas** (opción del espacio, por defecto `ON_PAYMENT`): *al pagar* — las compras con tarjeta se ven en Semana pero no suman al balance del mes, y el pago de la tarjeta suma como egreso; *al comprar* — la compra suma el día que se hace y el pago de la tarjeta es transferencia (no suma). Se usa una sola de las dos formas para no contar doble. Una devolución en la tarjeta y un traspaso entre tarjetas no suman en "al pagar". La tabla caso por caso está en `05-PLAN.md`, paso 5. Los reportes excluyen siempre los demás movimientos entre cuentas propias (aportes a ahorro, pagos de cuotas en modo "al comprar"). En modo "al pagar" se agrega la vista "Compras con tarjeta por categoría" para no perder el detalle.
3. La semana empieza según el espacio (`week_starts_on`) y "hoy" se calcula con su zona horaria. Las consultas agrupan con esa zona y ese inicio de semana.
4. Estados de trabajos de proyecto y de cuotas se derivan; no se escriben a mano.
5. Proyectos y metas nacen con solo el nombre; cada detalle es opcional y se puede agregar o quitar después.
6. El total de un proyecto o de una meta es el que puso la persona; sus trabajos o rubros son partes de él. Sin total manual, vale la suma de ellos.
7. Pagar una tarjeta se **registra** en la app; la app no se conecta al banco ni ejecuta pagos. `payment_url` es solo un acceso directo opcional.
8. Fechas de corte y pago de tarjeta: valor por defecto en la cuenta, ajustable por mes en `card_statements`.
9. Nada se borra físicamente; todo cambio relevante queda en `audit_log`.
10. Una transferencia es mover dinero propio entre cuentas propias; pagarle a otra persona (Yape, transferencia) es un egreso.
11. Los montos se muestran con la moneda de su cuenta; los totales, con la moneda base del espacio.

---

## 9. Pendiente

1. ~~Crear el repo `finanzas-web` y generar el cliente desde el contrato.~~ Hecho en F0.
2. Fase 1: registro, login, recuperar contraseña, configuración inicial, selector de espacios, Resumen, Semana, Nuevo movimiento, registro rápido móvil, cuentas.
3. Después, por fases (ver `03-BACK.md`, sección 15): tarjetas y cuotas, proyectos, metas, reportes, presupuestos e importación, invitaciones y roles.
4. Versión oscura del diseño y pruebas visuales en un viewport móvil y uno de escritorio.

### Notas del paso 3 (cuentas y categorías)

- Todos los endpoints de `/accounts` y `/categories` llevan la cabecera `X-Workspace-Id` del espacio actual. Sin ella: 400 `WORKSPACE_HEADER_REQUIRED`.
- «Eliminar» una cuenta o categoría puede archivarla en vez de borrarla (si tiene movimientos); la respuesta es 204 en ambos casos. Las cuentas archivadas solo vienen con `?includeArchived=true`; las categorías archivadas vienen en la lista con `archived: true` y no deben ofrecerse en los selectores.
- **Nombre ocupado por una archivada:** `ACCOUNT_NAME_TAKEN` también sale si la cuenta está archivada. Búscala con `?includeArchived=true` y ofrece reactivarla (`POST /accounts/{id}/restore`), usar otro nombre o borrarla con sus movimientos (`DELETE …?withTransactions=true`, solo el dueño y sin deshacer). Antes de borrar, muestra `GET …/deletion-preview`.
- **Mismo nombre:** dos cuentas pueden llamarse igual si cambia el tipo o la moneda. Donde solo se vea el nombre, muestra también el tipo y la moneda.
- **Tipos propios:** se leen de `GET /account-types` y se usan con `type: CUSTOM` y `customTypeId`.
- Las categorías admiten un solo nivel de subcategorías (`parentId` apunta a una categoría de primer nivel del mismo tipo).
- «Enlace al banco» solo acepta `http://` o `https://`; si la persona deja el campo vacío o solo con el prefijo, no se guarda enlace.
- Los montos admiten hasta 2 decimales.
- Un espacio nuevo empieza sin categorías: `GET /categories` puede venir vacía. Ofrece ejemplos y crea los elegidos con `POST /categories`; si no hay ninguna del tipo, pide la primera al registrar.

### Notas del paso 4 (movimientos, tipos de cambio y saldos)

- Los endpoints de `/transactions`, `/exchange-rates` y `/accounts/balances` llevan la cabecera `X-Workspace-Id`.
- **Registrar con reintentos seguros:** genera un UUID por intento de guardado y envíalo en `Idempotency-Key`; si la red falla, reenvía el MISMO cuerpo con la MISMA clave (no duplica). Para un movimiento distinto, clave nueva. Un 409 `IDEMPOTENCY_KEY_REUSED` significa que reutilizaste la clave con otro cuerpo.
- **Cuenta en otra moneda:** muestra el tipo de cambio sugerido (el último guardado con `GET /exchange-rates?from=USD&to=PEN`, el primero de la lista) y déjalo editable. Envía siempre en `exchangeRate` el que se ve: en un `PUT` sin él se recalcula con el último guardado. Registrar un movimiento no guarda su tipo de cambio para la próxima vez: si la persona escribió otro, guárdalo con `PUT /exchange-rates`, que reemplaza el de ese día si ya había uno. «Equivale a» = `amountBase` de la respuesta. Si responde 422 `EXCHANGE_RATE_REQUIRED`, pide el tipo de cambio.
- **Transferencia entre monedas:** pide también `toAmount` (lo que entra en la cuenta de destino); 422 `TO_AMOUNT_REQUIRED` si falta.
- **Pendientes:** `status: "PLANNED"` admite fecha futura y no afecta saldos; «Marcar como pagado» llama a `POST /transactions/{id}/confirm` (si su fecha era futura, pasa a contar desde hoy). Si el monto real cambió, edita antes con `PUT`.
- **Lista paginada:** del más reciente al más antiguo. Pide `limit` (50 por defecto, máx. 200) y, mientras la respuesta traiga `nextCursor`, pídelo tal cual en `cursor`. No interpretes ni modifiques el cursor.
- **Saldos:** `GET /accounts/balances` trae el saldo de cada cuenta activa, `balanceBase` (equivalente en la moneda base; puede faltar si no hay tipo de cambio) y `debt` en tarjetas (deuda en positivo). El total de la pantalla Cuentas se suma con `balanceBase`.
- Un movimiento ya realizado no puede tener fecha futura (400 en `date`): si la fecha es futura, ofrécelo como pendiente.

### Notas del paso 5 (reportes del Resumen y la Semana)

- **Semana:** `GET /reports/weekly?month=YYYY-MM` trae semanas completas y todos sus días, así que una semana que cruza de mes se dibuja con una sola respuesta. `days` va en orden: cada 7 elementos son una semana de `weeks`. Un día con lista vacía es «Sin movimientos».
- **Resumen:** Ingresos, Egresos y Balance del mes salen de `GET /reports/monthly?from=<día 1>&to=<último día>`. No sumes las semanas: incluyen días de los meses vecinos.
- Los días incluyen pendientes (`status: "PLANNED"`): márcalos como tales, no suman en los totales.
- Con el criterio «al pagar», una compra con tarjeta se ve en su día pero no está en el total de la semana: conviene indicarlo en el movimiento.
- El «Gasto diario promedio» se calcula en la pantalla: egresos de la semana ÷ 7.
- `savingsRate` (0.136 = 13.6 %) no viene en un mes sin ingresos: muestra «—».
- Totales y promedios están en la moneda base del espacio; `amount` de cada movimiento, en la de su cuenta.

### Notas del paso 6 (gastos recurrentes)

- Una regla lleva `dayOfMonth` (cada mes) o `dayOfWeek` (cada semana, `MONDAY` a `SUNDAY`), nunca los dos: 400 si faltan o sobran.
- `nextRun` falta si la regla está en pausa o ya terminó: muestra «En pausa» (`active: false`) o «Terminada».
- `PUT` reemplaza la regla: envía todos los campos. Si no mandas `isEstimated` o `active`, se conservan; si no mandas `endDate`, la regla deja de tener fin.
- Al crear una regla que ya tocaba este mes (o que toca hoy), su movimiento aparece en menos de un minuto, no en la respuesta: refresca la lista de movimientos.
- Una regla nueva nunca genera meses anteriores al actual, aunque `startDate` sea antigua. Si la persona quiere registrar el pasado, que lo haga a mano.
- Una regla estimada genera un pendiente: «Marcar como pagado» usa el flujo del paso 4 (editar el monto con `PUT` si cambió y luego `confirm`).
- Al pausar, los meses de la pausa no se recuperan. Borrar una regla no toca los movimientos ya generados. Editarla cambia los que siguen por confirmar (paso 35), menos lo corregido a mano; los confirmados no se tocan.
- Borrar una cuenta que usa una regla activa responde 409 `ACCOUNT_IN_USE`: ofrece ir a la regla para cambiarla, pausarla o borrarla.
- El movimiento lleva el nombre de la regla en `note`, y como autor (`createdBy`) a la persona dueña del espacio.

### Notas del paso 7 (compras en cuotas)

- `annualRate` va como decimal (0.24 = 24 %) y solo con `interestType: "RATE"`. Es la tasa efectiva anual.
- **Lo más habitual es no conocer la tasa:** ofrece primero «Cuota aproximada (opcional)» y envíala en `estimatedInstallment`; deja la tasa como opción avanzada. No se pueden enviar las dos.
- `registerPurchase: true` crea además el egreso de la compra y exige `categoryId`. Si la compra ya está registrada, envíalo en `false` para no duplicarla.
- Al pagar, propón `estimatedAmount` como `actualAmount`. La parte que pasa del capital aparece como movimiento aparte en «Intereses y comisiones»: en un plan con interés, siempre.
- Si la cuenta de origen y la tarjeta tienen monedas distintas, `actualAmount` va en la moneda de la tarjeta. Muestra el tipo de cambio editable y envíalo en `exchangeRate` (moneda de la cuenta por 1 de la tarjeta); sin él se usa el último guardado o responde 422 `EXCHANGE_RATE_REQUIRED`.
- **Deshacer un pago:** `DELETE /transactions/{paymentTransactionId}`. La cuota vuelve a pendiente y sus intereses se borran. No hace falta borrar el movimiento de intereses a mano. Editar ese movimiento no cambia la cuota.
- `pendingPrincipal` es solo capital, sin intereses futuros.
- Borrar un plan no borra la compra: ofrece borrar también ese movimiento desde Semana.
- Una tarjeta con un plan activo no se puede borrar ni cambiar de moneda (409 `ACCOUNT_IN_USE`).

### Notas del paso 8 (proyectos)

- `budget` y `remaining` no vienen si el proyecto no tiene presupuesto: muestra «Sin presupuesto», no 0. `remaining` tampoco viene en un trabajo sin presupuesto.
- `remaining` negativo es lo pagado de más.
- Manda el total manual (`budgetTotal`); los trabajos son partes de él. Enseña cuánto está repartido y avisa si suman más. Sin total manual, el presupuesto es su suma (paso 24, ADR 0031).
- Lo pagado sin trabajo = `paid` del proyecto − la suma de `paid` de los trabajos.
- Presupuestos y pagado están en la moneda base; `amount` de cada pago, en la de su cuenta.
- El pago es un movimiento normal: se edita, se borra y se confirma en `/transactions/{id}`, y los estados se recalculan. Al editarlo con `PUT` envía también `projectId` y `projectItemId`, o se desvincula.
- «Pago 3 de 4» se deduce del orden por fecha; la lista de pagos hechos sale de `GET /transactions?projectId=…`.
- `POST …/payment-plan` guarda todos los pagos o ninguno (máximo 60). No acepta `Idempotency-Key`: desactiva el botón mientras responde.
- `PUT` reemplaza los datos: lo que no envíes se borra, menos el estado del proyecto y `sortOrder`, que se conservan.
- Un proyecto con pagos, aunque solo sean programados, no se borra (409 `PROJECT_HAS_PAYMENTS`): ofrece cancelarlo.

### Notas del paso 34 (tarjeta en dos monedas)

- `PUT /accounts/{id}/extra-currency` activa la segunda moneda. `GET /accounts` trae las dos cuentas: la segunda lleva `mainCardId`. Muéstralas como una sola tarjeta.
- Una compra en dólares usa el id de la segunda cuenta en `accountId`; lo demás de la tarjeta (corte, estado de cuenta, historial, pago), siempre el de la principal.
- `GET /transactions?accountId=` con la principal trae los movimientos de las dos.
- `POST /accounts/{id}/card-payments` paga las dos deudas y anota los intereses, con `Idempotency-Key` de 91 caracteres como mucho. Responde `payment` y, si hubo, `extraPayment`.

### Notas del paso 9A (metas de ahorro y aportes)

- Sin monto objetivo no vienen `targetAmount`, `remaining` ni `progressPct`: muestra «Idea», no 0 %.
- `progressPct` puede pasar de 100; `remaining` se queda en 0. La meta no cambia sola a `ACHIEVED`: al llegar a 100 % ofrece marcarla.
- Manda el monto que puso la persona; los rubros son partes de él. Enseña cuánto está repartido y avisa si suman más. Sin monto, vale su suma y viene `targetFromItems: true`: al editar la meta no envíes ese `targetAmount`, o quedaría fijo (paso 25, ADR 0032).
- Aporte real: `fromAccountId` es siempre la cuenta de la que sale el dinero. En un retiro (monto negativo) es la cuenta de ahorro.
- Si la otra cuenta está en otra moneda, envía `exchangeRate` (unidades de esa cuenta por 1 de la meta) o se usa el último guardado; si no hay, 422 `EXCHANGE_RATE_REQUIRED`: pídelo.
- Envía siempre `Idempotency-Key` al aportar.
- Un aporte real (con `transactionId`) se corrige o se borra en `/transactions/{transactionId}`. Uno de seguimiento se borra con `DELETE …/contributions/{contributionId}`; para corregirlo, bórralo y apúntalo de nuevo.
- `PUT` de la meta reemplaza los datos: lo que no envíes se borra, menos `status`, `currency` y `priority`. La ficha va aparte, en `/profile`, y no se toca.
- `priority` 0 = sin prioridad, al final de la lista.
- En `GET /savings/summary`, `totalSaved` va en la moneda base. Si viene `currenciesWithoutRate`, falta un tipo de cambio y esas metas no están sumadas: avísalo.
- `coverUrl` no viene si la meta no tiene foto (ver las notas del paso 9B).

### Notas del paso 9B (avance, simulador y foto)

- Lo que no se puede calcular **no viene**: sin monto objetivo solo llegan `saved` y `averageMonthly`; sin fecha objetivo no vienen `requiredMonthly` ni `onTrack`; sin ritmo de ahorro, o si se tardaría más de 100 años, no vienen los meses ni la fecha.
- El ritmo es `plannedMonthly` o, si no hay, el promedio real. `onTrack` y `reachable` usan siempre el promedio real.
- `averageMonthly` cuenta el mes en curso y los 5 anteriores, divide siempre entre 6 y puede ser negativo si hubo más retiros que aportes.
- Los aportes necesarios llegan con céntimos (1,866.67); redondea hacia arriba solo al mostrarlos.
- El simulador se puede llamar mientras se mueve el control: espera unos 300 ms entre cambios.
- Foto: súbela con `FormData` en el campo `file`, sin fijar `Content-Type` a mano. Las fotos del celular suelen pesar más de 5 MB: redúcelas antes de enviarlas.
- `coverUrl` exige sesión y `X-Workspace-Id`, así que no sirve directamente en un `<img src>`: pídela con el cliente HTTP y usa `URL.createObjectURL`. Cambia con cada foto, y la respuesta lleva `ETag`.
- No se puede borrar un aporte si después hubo retiros que dependen de él (400 en `contributionId`): hay que borrar antes esos retiros.

### Notas del paso 10 (reportes completos y exportación)

- **Por categoría:** pide un mes completo (`from` = día 1, `to` = último día) con `compare=avg6m`; el promedio es mensual, así que no lo compares con rangos más largos. Sin `variationPct` (promedio 0) muestra «Nuevo».
- La fila «Pago de tarjetas» no trae `categoryId`: solo aparece con el criterio «al pagar». Al tocarla, abre «Compras con tarjeta por categoría».
- Las filas suman los egresos del mes de `/reports/monthly`. «Compras con tarjeta» es otra vista: no la sumes a ellas.
- **Ahorro neto:** el mes en curso viene incluido y está incompleto; conviene distinguirlo en el gráfico.
- **Compromisos:** el primer mes es el que está en curso y solo trae lo que falta pagar. Es un estimado. Si responde 422 `EXCHANGE_RATE_REQUIRED`, el mensaje dice de qué moneda falta el tipo de cambio: ofrece registrarlo.
- **CSV:** pídelo con el cliente HTTP (exige sesión y `X-Workspace-Id`) como `blob` y descárgalo con `URL.createObjectURL`; un enlace directo no funciona. Pon tú el nombre del archivo.
- **Foto de la meta:** `DELETE /savings/goals/{goalId}/cover` la quita. Para cambiarla basta con subir otra.

### Notas de los pasos 11 a 13 (presupuestos, importación, historial y sesiones)

- **Presupuestos:** `GET /budgets?month=` trae los límites; lo gastado sale de `GET /reports/by-category` del mismo mes. Con `ON_PAYMENT` hay que sumarle `GET /reports/card-purchases-by-category`: si no, lo comprado con tarjeta no cuenta en su categoría. Un límite de 0 es válido.
- **Historial:** al editar, `changes` trae también campos con `before` y `after` iguales: dicen de cuál se trata y no son un cambio. El nombre de quien lo hizo viene en `userName`, también si ya no es miembro; se cambia con `PUT /me`.
- **Eliminar la cuenta o un espacio:** `deletionAt` aparece en `User` y en `Workspace` cuando está programado. Un espacio funciona igual hasta esa fecha. Una cuenta no: la primera petición cierra todas las sesiones y, al volver a entrar, solo se puede recuperar (`DELETE /me/deletion`), cambiar lo elegido, descargar y salir; lo demás responde 403 `ACCOUNT_LEAVING`. En el espacio, `deletionReason` dice por qué: con `NEW_OWNER_LEFT` avisa al dueño para que elija a otra persona, que no puede ser alguien con `leaving: true` (repite `POST /me/deletion`; la fecha no cambia). Si al irse esa persona faltaban menos de 3 días, `deletionAt` se mueve a 3 días desde entonces. Con `NEW_OWNER_PENDING` hay alguien de fuera invitado que aún no acepta. Una invitación con el rol `OWNER` da el espacio: si trae `handoverAt`, ese día; si no, al aceptar. `otherWorkspaces` son los demás que se aceptan o rechazan con ese mismo enlace. Al llegar el día de la cuenta, las peticiones responden 401.
- **Color de la app:** viene en `User.accentColor` y se cambia con `PUT /me/appearance`. Es el nombre de un color, no su tono: los tonos los define la interfaz. Claro u oscuro se guarda en cada equipo.
- **Idioma:** viene en `User.locale` (`es-PE` o `en-US`) y se cambia con `PUT /me/language`. Manda siempre `Accept-Language` con el idioma en que está la app: decide el de los errores, el del CSV exportado y, al registrarse, el de la cuenta.
- **Sin espacios:** `GET /workspaces` puede responder una lista vacía. Ofrece crear el primero con `POST /workspaces`. Al registrar, envía `createWorkspace: false` para que no se cree ninguno por defecto.
- **Importar:** sube el archivo con `FormData` en `file`, muestra `GET /imports/{id}` y confirma aparte. Pinta el motivo de cada fila con error. Tras confirmar, ofrece «Deshacer» (`DELETE /imports/{id}`).
- Confirmar puede importar menos filas que las previstas: vuelve a mostrar los contadores de la respuesta.
- **Borrar un movimiento:** ofrece «Deshacer» unos segundos con `POST /transactions/{id}/restore`. Con 409 `TRANSACTION_NOT_RESTORABLE` muestra el `detail`.
- **Historial:** solo para el dueño. La respuesta es `{ items, nextCursor }`. `changes` trae por campo `before` y `after`; falta el que no exista.
- **Sesiones** (Ajustes): `device` es el `User-Agent` completo; muestra navegador y sistema. Marca la que trae `current`.
- **Salir de un espacio:** `DELETE /workspaces/{id}/members/{miUserId}`; después cambia a otro espacio.
- **Confirmar el correo:** `emailVerified` viene en `user` (registro, login y `GET /me`). En `false`, muestra un aviso con «Reenviar» (`POST /auth/resend-verification`) y no llames a `GET /me/invitations`: responde 403 `EMAIL_NOT_VERIFIED`, igual que invitar y aceptar.
- **Pantalla `/verify-email`:** lee `#token=`, limpia la URL y llama a `POST /auth/verify-email`. Si no hay sesión, pide iniciarla y continúa después. Con 404, ofrece reenviar.
- **Invitación sin cuenta:** crear cuenta → confirmar el correo → aceptar. Guarda el token de la invitación mientras tanto.
- **Borrar la compra de un plan de cuotas**, también terminado, responde 409 `TRANSACTION_IN_USE`: mostrar el mensaje y un acceso a Cuotas para borrar el plan.
- **Editar un movimiento:** envía la `version` que trajo al abrirlo. Con 409 `TRANSACTION_CHANGED`, muestra el mensaje y ofrece volver a cargarlo; no lo reintentes sin ella.
- **Tipo de cambio en proyectos y cuotas:** envía `exchangeRate` con el pago o la compra. Ya no hace falta guardarlo antes con `PUT /exchange-rates` para que se use.
- **503 `SERVICE_BUSY`:** el servidor está ocupado. Espera lo que diga `Retry-After` y ofrece reintentar.
- **429:** `Retry-After` dice cuántos segundos esperar. También puede llegar al cambiar la contraseña y al subir una importación (ahí, si es por haber varias en curso, basta esperar 10 segundos y reintentar). El navegador puede leer `X-Request-Id`, `Content-Disposition`, `ETag` y `Retry-After`.
- El API solo acepta peticiones desde `FRONTEND_URL` (en desarrollo, `http://localhost:4200`).
