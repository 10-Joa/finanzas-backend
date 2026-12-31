# Finanzas Personales: índice y contexto general

> Versión 1.0 · estado: **diseño y arquitectura cerrados, fase 0 entregada**. Este es el punto de entrada: léelo primero y adjunta solo los documentos de la capa en la que vas a trabajar.

## 1. Qué es el proyecto

Aplicación web (PWA) para llevar finanzas personales, que reemplaza un Excel: ingresos y egresos por semana y mes, cuentas y tarjetas, compras en cuotas, proyectos con presupuesto y pagos, metas de ahorro con proyecciones, reportes. Funciona en PC, tablet y celular, se puede compartir con roles, y cada persona tiene su propio espacio de finanzas. Monedas, zona horaria y criterio de tarjetas son configurables por espacio.

## 2. Mapa de documentos

| Documento | Contiene | Adjúntalo cuando vayas a trabajar en |
|---|---|---|
| `01-BD.md` | Esquema real (V1 a V19), convenciones, reglas de integridad, modelo por módulo, cómo levantar Postgres | Migraciones, consultas, reportes SQL |
| `02-API.md` | Contrato OpenAPI: convenciones, las 135 operaciones, flujos de invitación y contraseña, reportes | Controladores, DTOs, cliente del frontend |
| `03-BACK.md` | Estado del código, arquitectura hexagonal y modular, seguridad, reglas de dominio, buenas prácticas, pruebas, próximos pasos | Casos de uso, dominio, adaptadores |
| `04-FRONT.md` | Pantallas, principios de experiencia, tokens de diseño, arquitectura Angular, responsive, integración con el API | Interfaz |
| `05-PLAN.md` | Plan paso a paso para terminar el back y el front: estado, reglas de trabajo, cada paso con endpoints, reglas, piezas, trampas y pruebas, decisiones abiertas y cómo retomar en un chat nuevo | Al retomar el trabajo o planificar el siguiente paso |
| `07-DESPLIEGUE.md` | Los entornos, las variables de producción y lo que se comprueba antes de publicar | Piloto en Docker y publicación |

Cada uno incluye las reglas de negocio, así que se entiende solo. Documento histórico completo: `finanzas-diseno.md` (v2.4); la versión de trabajo es la dividida en estos cuatro.

## 3. Estado actual

| Pieza | Estado |
|---|---|
| Diseño visual (canvas, 41 pantallas) | Hecho: https://claude.ai/artifact/TMDvXHitrpQAwcAWptof5y |
| Base de datos | Migraciones de Flyway V1 a V19 (`src/main/resources/db/migration`); se aplican solas al arrancar el API. También se puede crear a mano: `db/README.md` |
| Contrato del API | Hecho: 96 rutas, 135 operaciones, validado; todas implementadas |
| Backend | Pasos 0 (fundación), 1 y 1b (autenticación con JWT RS256 y sesiones revocables) en el repositorio; paso 2 (espacios, miembros e invitaciones, filtro `X-Workspace-Id`) entregado y probado con Postman; paso 3 (cuentas, estados de tarjeta y categorías) probado con Postman; paso 4 (movimientos, tipos de cambio y saldos) probado con Postman; paso 5 (reportes del Resumen y la Semana) probado con Postman; paso 6 (gastos recurrentes y su job) probado con Postman; paso 7 (compras en cuotas) probado con Postman; paso 8 (proyectos) probado con Postman; paso 9A (metas de ahorro y aportes) probado con Postman; paso 9B (avance, simulador y foto de las metas) probado con Postman; paso 10 (reportes completos y exportación CSV) probado con Postman; pasos 11 a 13 (presupuestos, importación, historial, sesiones, límites, Flyway y despliegue) probados con Postman. **Backend terminado, salvo elegir cómo se envía el correo real** |
| Frontend | Pasos F0 (fundación), F1 (acceso), F2 (espacios y ajustes), F3 (cuentas y categorías), F4A (registrar movimientos), F4B (Semana y Resumen), F5 (cuotas y fijos), F6 (proyectos), F7 (metas de ahorro), F8 (reportes) y F9 (presupuestos, importación e historial) hechos en `finanzas-web`. Estado y plan: `finanzas-web/docs/02-PLAN.md` |
| Docker | `finanzas-deploy`: PostgreSQL 17 + Mailpit (+ API opcional) |
| Siguiente | El frontend, paso F4. **Para retomarlo lee primero `finanzas-web/docs/01-CONTINUAR.md`**; para el backend, `06-CONTINUAR.md` |

## 4. Repositorios

| Repo | Contenido |
|---|---|
| `finanzas-backend` | Backend Spring Boot WebFlux + Gradle, migraciones, contrato OpenAPI |
| `finanzas-web` | Frontend Angular: https://github.com/10-Joa/finanzas-web |
| Despliegue | Aún no existe: se crea al preparar la publicación (requisitos en `06-CONTINUAR.md`, sección 6) |

## 5. Levantar la base de datos

```bash
docker run -d --name finanzas-postgres -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p 5432:5432 -v finanzas_pgdata:/var/lib/postgresql/data postgres:17
```

Útiles: `docker ps` · `docker logs finanzas-postgres` · `docker exec -it finanzas-postgres psql -U finanzas -d finanzas` (entrar a SQL) · `docker stop finanzas-postgres` / `docker start finanzas-postgres` · `docker rm -f finanzas-postgres` y `docker volume rm finanzas_pgdata` (borrar todo). Si el puerto 5432 está ocupado, usa `-p 5433:5432` y corre el API con `DB_PORT=5433`. Alternativa con compose: `cd finanzas-deploy && docker compose up -d` (agrega también Mailpit).

## 6. Glosario

| Término | Significado |
|---|---|
| Espacio (workspace) | Conjunto independiente de datos, moneda y miembros. Cada persona recibe uno propio al registrarse y puede crear o unirse a más |
| Movimiento (transacción) | Ingreso, egreso o transferencia. Es el único registro de dinero; todo lo demás son vistas |
| Transferencia | Mover dinero propio entre cuentas propias (a una tarjeta, a ahorro). Pagarle a otra persona es un egreso |
| `POSTED` / `PLANNED` | Movimiento real / movimiento pendiente o programado (no afecta saldos hasta confirmarse) |
| Criterio de tarjetas | `ON_PAYMENT` (por defecto): la compra con tarjeta suma al balance al pagar la tarjeta. `ON_PURCHASE`: suma el día de la compra |
| Proyecto | Algo con presupuesto, trabajos y pagos (una obra, una compra grande, un evento). Antes "obras" |
| Área / trabajo | Niveles opcionales dentro de un proyecto (cocina, enchape) |
| Meta de ahorro | Objetivo con monto opcional, aportes, proyección y ficha (destino, fecha, lugares, rubros) |
| Aporte | Dinero apartado para una meta; con movimiento real (transferencia) o solo seguimiento |
| Cuota | Pago programado de una compra a plazos sobre una tarjeta; monto estimado y monto real |
| Rol | Dueño (todo), Editor (registra y edita), Visualizador (consulta) |

## 6b. Decisiones tomadas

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
| Espacios y roles | Cada persona con los espacios que cree o a los que la inviten; Dueño, Editor, Visualizador; sin administrador global con acceso a finanzas |
| Invitaciones | Por correo, enlace de un solo uso; si no hay cuenta se crea al aceptar |
| Contraseñas | Recuperación por correo con respuesta genérica; cambio dentro de Ajustes |
| Correo | Puerto con adaptador (SMTP o proveedor); Mailpit en desarrollo; Gmail para probar; Resend con dominio propio al publicar (ADR 0021) |
| Nombres de cuentas | Libres; sin cuentas por defecto; el tipo es solo una etiqueta de comportamiento |
| Nombre del módulo | "Proyectos" (antes "Obras"), en toda la interfaz |
| Módulos por espacio | Mismos módulos en todos los espacios, activables o desactivables en Ajustes; datos independientes sin transferencias entre espacios |
| Invitaciones | Por correo, por WhatsApp (enlace `wa.me`) o con enlace copiable |

---

## 7. Reglas de negocio clave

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

## 8. Cómo retomar el trabajo en un chat nuevo

Adjunta este índice y el documento de la capa (o capas) que vas a tocar. Plantilla:

> Continuamos el proyecto Finanzas Personales. Adjunto `00-INDICE.md` y `0X-CAPA.md`. Quiero trabajar en: [tarea concreta, por ejemplo "implementar el registro y login con JWT" o "la pantalla de Reportes"]. Respeta las reglas de negocio y la arquitectura de los documentos, y avísame si algo del documento choca con lo que pido.

Al terminar una tarea, actualiza el documento de la capa afectada (estado, decisiones, pendientes) para que el siguiente chat parta de lo real.
