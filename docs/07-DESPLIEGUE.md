# Despliegue: qué necesita el backend para publicarse

> **Publicado el 2026-12-31:** API en Render, base en Neon y web en Vercel, desde la rama `produccion`. Este documento dice qué configurar y con qué se comprobó. El piloto en Docker está en `piloto/README.md`.

## 1. Los tres entornos

| Entorno | Para qué | Base de datos |
|---|---|---|
| Desarrollo | Programar y corregir: base en Docker, API y web desde el editor o la terminal | `finanzas-postgres`, puerto 5432 |
| Piloto | Usar la app en tu equipo como si estuviera publicada | Propia, con sus datos aparte |
| Producción (rama `produccion`) | La app publicada, cada parte en su servicio | La del servicio elegido |

Los tres usan la misma imagen o el mismo código; solo cambian las variables. El piloto y producción usan el perfil `prod`.

## 2. Variables del perfil `prod`

Con `SPRING_PROFILES_ACTIVE=prod`, si falta una obligatoria el API no arranca y dice cuáles.

| Variable | Obligatoria | Qué es |
|---|---|---|
| `DB_HOST`, `DB_NAME` (`DB_PORT`, 5432) | Sí | La base. En un servicio con agrupador de conexiones, la dirección **directa** |
| `DB_USER`, `DB_PASSWORD` | Sí | El usuario del API: solo lee y escribe datos |
| `DB_MIGRATION_USER`, `DB_MIGRATION_PASSWORD` | Sí | El dueño de las tablas, para las migraciones |
| `DB_SSL_MODE` | Sí | `verify-full`. `disable` solo si la base está en la misma red de Docker |
| `FRONTEND_URL` | Sí | La dirección de la web, con `https://`. En el piloto, `http://localhost:…` |
| `TRUSTED_PROXIES` | Sí | Cuántos proxies hay delante del API. 0 si ninguno. Ver la sección 4 |
| `JWT_PRIVATE_KEY_LOCATION`, `JWT_PUBLIC_KEY_LOCATION` | Sí | Archivos PEM con las claves. Ver la sección 3 |
| `MAIL_FROM` | Sí | El remitente |
| `MAIL_PROVIDER` | No | `smtp` (por defecto) o `brevo` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USER`, `MAIL_PASSWORD` | Con `smtp` | El servidor de correo |
| `MAIL_API_KEY` | Con `brevo` | La clave de su API |
| `PORT` | No | Puerto donde escucha (8080). Algunos servicios la ponen solos |
| `RECURRING_JOB_INITIAL_DELAY` | No | Cuánto espera tras arrancar para revisar los fijos (20 segundos) |
| `RECURRING_JOB_INTERVAL` | No | Cada cuánto se revisan los fijos (15 minutos) |
| `DAILY_EMAILS` | No | Correos al día (70). Por debajo del tope del proveedor |

Con `prod`, Swagger queda apagado y las claves JWT no se generan solas.

## 3. Preparar la base y las claves

1. **El usuario del API:** `db/usuarios.sql`. Los comandos están en `db/README.md`.
2. **Las claves JWT**, unas distintas para cada entorno y fuera del repositorio:

```
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out private.pem
openssl pkey -in private.pem -pubout -out public.pem
```

## 4. Antes de publicar, comprobar

- **Dónde va cada parte:** web en Vercel, API en Render y base en Neon, los dos últimos en Virginia. La web llama directo al API, sin proxy: por eso `FRONTEND_URL` debe ser exacta (CORS).
- **A demanda:** Render duerme el API a los 15 minutos sin uso y no se le visita para evitarlo. La web espera en `/actuator/health/liveness`, que por eso acepta llamadas desde `FRONTEND_URL`.
- **`TRUSTED_PROXIES`:** hay que medirlo en el servicio elegido, porque depende de cuántos intermediarios añaden su dirección. Con un número de menos, todos comparten el límite de intentos; con uno de más, cualquiera puede evitarlo.
- **Vigilar que está vivo:** `/actuator/health/liveness`. No consulta la base, así que no la despierta. `/actuator/health` sí la consulta, y exige sesión.
- **Poca CPU:** en un contenedor con 0,1 CPU y 512 MB el API tardó 113 segundos en arrancar. Con `JAVA_TOOL_OPTIONS=-XX:TieredStopAtLevel=1 -XX:+UseSerialGC`, 56 segundos.
- **Mientras duerme** no se generan los fijos ni salen los recordatorios. Los fijos se ponen al día 20 segundos después de arrancar (`RECURRING_JOB_INITIAL_DELAY`). Si la fecha de borrar una cuenta llegó sin haber avisado, se aplaza 3 días y se avisa.
- **Límites diarios:** correos, registros y copias cargadas se guardan en la base (`usage_counters`), así que reiniciar no los pone a cero.
- **Correo confirmado:** hace falta para subir fotos, importar, y cargar o descargar copias y reportes (ADR 0045).
- **Correo:** si el servicio no deja salir SMTP, `MAIL_PROVIDER=brevo`.
- **Correo sin dominio propio:** Brevo cambia el remitente por uno suyo (`…@….brevosend.com`). Probado desde el piloto: llega a la bandeja principal. Si a alguien le cae en spam, hace falta un dominio.
- **Copias de la base:** `db/respaldo.sh` y `db/restaurar.sh`. Una por semana y otra antes de publicar una migración. Nunca como archivos de una CI pública.

## 5. Con qué se comprobó

La imagen con el perfil `prod`, 512 MB, una CPU, los dos usuarios de la base y claves propias:

| Prueba | Resultado |
|---|---|
| Arrancar sin configurar | Se detiene y enumera lo que falta |
| 20 personas subiendo 60 MB a la vez | 2 atendidas y 18 con 429. Sin reinicios |
| 20 personas cargando una copia a la vez | Las que caben por turnos; el resto recibe 429 y puede repetir |
| Memoria después | 250 MB de 512 |
| Copia, restauración en otra base y rechazo de una base con datos | Correcto |

**Certificado de Neon:** comprobado con `psql` y `verify-full`, y su autoridad está entre las de confianza de la imagen de Java.

**Sin comprobar hasta publicar:** el API conectado a la base real, la lectura de los archivos secretos del servicio y el valor de `TRUSTED_PROXIES`.
