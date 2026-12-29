# Prueba piloto

La app entera en tu equipo, como si estuviera publicada: web, API y base, cada una en su contenedor. Tiene sus propios datos y no toca los de desarrollo. Los dos pueden estar encendidos a la vez.

| | Desarrollo | Piloto |
|---|---|---|
| Web | http://localhost:4200 | http://localhost:8081 |
| API | http://localhost:8080 | Sin puerto: solo se llega por la web (`/api`) |
| Base | `localhost:5432` | `localhost:5433`, usuario `dueno` |
| Código | El que estás escribiendo | El de la última vez que lo actualizaste |

## Usarlo

Con Docker Desktop encendido, los dos repositorios en la misma carpeta y desde **Git Bash**, en `finanzas-backend`:

| Comando | Qué hace |
|---|---|
| `bash piloto/piloto.sh` | Lo enciende todo. La primera vez también lo prepara y tarda unos minutos |
| `bash piloto/piloto.sh actualizar` | Le pasa tu código actual, del backend y de la web |
| `bash piloto/piloto.sh detener` | Lo apaga. Los datos se quedan |
| `bash piloto/piloto.sh copia` | Guarda una copia de la base |
| `bash piloto/piloto.sh restaurar` | Vuelve a la última copia |
| `bash piloto/piloto.sh correo` | Vuelve a tomar los datos del correo del `.env` |
| `bash piloto/piloto.sh estado` | Qué está encendido |
| `bash piloto/piloto.sh registro` | Los logs del backend, en vivo |

En el día a día bastan dos: el primero para encender y `actualizar` cuando haya cambios.

### `actualizar`

- Toma lo que haya en las dos carpetas en ese momento, **incluso sin commit** y en la rama en que estén. Lo normal es tener las dos en `main` y al día.
- Mientras no lo ejecutes, programar no afecta al piloto.
- Antes de cambiar nada guarda una copia de la base. Si el código nuevo no compila, sigue funcionando el anterior.

### `detener`

- Es lo mismo que apagar el grupo `finanzas-piloto` en Docker Desktop. También se puede volver a encender desde allí.
- Si no lo detienes, se enciende solo al abrir Docker Desktop.

### Guardar y restaurar una copia

En Git Bash, desde `finanzas-backend` y con Docker Desktop abierto.

**1. Guardar** (`copia`), con el piloto encendido:

```bash
bash piloto/piloto.sh copia
```

Al terminar dice el nombre del archivo, por ejemplo `backups/piloto/finanzas-20261228-225220.dump`: el día y la hora en que se hizo.

**2. Ver qué copias hay:**

```bash
ls backups/piloto
```

**3. Restaurar** (`restaurar`) la última, o la que elijas por su nombre:

```bash
bash piloto/piloto.sh restaurar
bash piloto/piloto.sh restaurar finanzas-20261228-225220.dump
```

Dice qué copia va a usar y pide escribir `si`. Con cualquier otra respuesta no cambia nada. Al terminar muestra `Restaurado:` y el piloto queda encendido.

**Qué hay que saber:**

- Restaurar devuelve **toda** la base a ese momento: lo anotado después deja de verse. No hay que vaciar nada antes.
- **Para deshacerlo**, ejecuta `restaurar` otra vez, sin nombre: antes de cambiar nada se guarda lo que había, y esa pasa a ser la última copia.
- Si la copia está dañada o algo falla antes del cambio, los datos se quedan como estaban.
- Cierra las conexiones que miren la base, como DBeaver. Después hay que volver a conectarse.
- `actualizar` ya guarda una copia. A mano, hazla antes de algo delicado: borrar muchos datos o cambiar algo desde DBeaver.
- Quedan las 14 últimas y no se suben. Tienen los datos sin cifrar.
- El `.dump` no se abre como texto ni en DBeaver: solo sirve para restaurar.

### `registro`

- Sirve para ver qué pasó si algo falla. Se sale con `Ctrl+C`, y el piloto sigue encendido.

## Qué es cada contenedor

| En Docker Desktop | Qué es | Cómo se ve |
|---|---|---|
| `db-1` | La base, con tus datos | Encendido |
| `usuarios-1` | Crea en la base el usuario del API y termina | **Apagado: es lo normal** |
| `api-1` | El backend | Encendido |
| `web-1` | La web, que lleva `/api` al backend | Encendido |
| `mailpit-1` | Los correos de prueba. Solo está si no hay correo real | Encendido |

`usuarios-1` hace una tarea de un segundo cada vez que se enciende el piloto con `piloto.sh`. El API entra a la base con ese usuario, que lee y escribe datos pero no puede cambiar ni borrar tablas. No hay que encenderlo a mano. Tampoco conviene borrarlo: ver «Si se pierde `piloto/.env`».

## Correo

Aquí siempre hay que confirmar el correo, como en producción. La primera vez, el piloto mira el `.env` del backend:

- **Con una clave de correo** (Gmail o Brevo), envía correos de verdad.
- **Sin ella**, los guarda Mailpit: se leen en http://localhost:8026 y no llegan a nadie.

Si cambias los datos del correo en el `.env`, por ejemplo de Gmail a Brevo, ejecuta `bash piloto/piloto.sh correo`: los copia y reinicia el API. Solo toma las líneas `MAIL_…`; el resto del `.env` no afecta al piloto. Así se prueba Brevo antes de publicar.

No escribas las líneas `MAIL_…` en `piloto/.env`: ese comando las sustituye por las del `.env` del backend. `MAIL_ENABLED` tampoco cuenta aquí: con el perfil `prod` el correo está siempre encendido.

## Datos

- Viven en el volumen `finanzas-piloto_datos`. Detener o actualizar no los borra. **`docker compose down -v` y borrar ese volumen en Docker Desktop sí los borran.**
- Para traer lo que ya tienes en desarrollo: en su web, Ajustes → Copia de seguridad, y carga ese archivo en el piloto.
- Una versión nueva puede cambiar las tablas. Volver al código anterior no las devuelve: por eso `actualizar` guarda antes una copia.
- `piloto/.env` (contraseñas) y `piloto/secretos/` (claves de las sesiones) se crean solos y no se suben.

**Si se pierde `piloto/.env`:** no borres los contenedores, que aún saben las contraseñas. `docker inspect finanzas-piloto-usuarios-1` las muestra: `PGPASSWORD` es `DB_MIGRATION_PASSWORD`, y `DB_PASSWORD` lleva el mismo nombre. Escribe esas dos líneas en `piloto/.env` y ejecuta `bash piloto/piloto.sh correo`.

## Verla con DBeaver

Nueva conexión → PostgreSQL, con el piloto encendido:

| Campo | Valor |
|---|---|
| Host y puerto | `localhost`, `5433` |
| Base de datos | `finanzas` |
| Usuario | `dueno` (sin ñ) |
| Contraseña | La de `grep DB_MIGRATION_PASSWORD piloto/.env`, lo que va después del `=` |

Ese usuario puede borrarlo todo: para mirar, activa «Solo lectura» en la conexión. Las tablas se cambian con Flyway, no a mano.

## Otros puertos

Añade a `piloto/.env` las líneas `PUERTO_WEB`, `PUERTO_BASE` o `PUERTO_CORREO`. Si la web está en otra carpeta, `CARPETA_WEB`.
