# Base de datos: crearla, actualizarla y vaciarla

La base se puede crear de dos maneras y el resultado es el mismo:

| Manera | Cómo |
|---|---|
| **A mano** | Con los scripts de esta carpeta. No hace falta el backend |
| **Sola** | Al arrancar el backend, Flyway aplica lo que falte de `src/main/resources/db/migration` |

Se pueden mezclar: los scripts anotan en la tabla `flyway_schema_history` qué versión tiene la base. Si la creas a mano y luego arrancas el backend, no repite nada.

| Archivo | Para qué | ¿Borra datos? |
|---|---|---|
| `finanzas-schema.sql` | Crea **toda** la base, desde cero hasta la última versión | No: exige una base vacía |
| `cambios/V10…` en adelante | Los `ALTER TABLE` y demás cambios de cada versión, para actualizar una base que ya existe | No |
| `limpiar-datos.sql` | Vacía todas las tablas y conserva su estructura | **Sí, todos** |
| `finanzas-reset.sql` | Borra todas las tablas y deja la base vacía | **Sí, todo** |
| `generar.py` | Vuelve a escribir los scripts cuando hay una migración nueva | No |

Los comandos se ejecutan desde la raíz de `finanzas-backend` y valen igual en PowerShell y en Git Bash. En DBeaver o pgAdmin, abre el archivo conectado a la base `finanzas` y ejecútalo **como script**.

## 1. Crear la base desde cero

**Si no tienes el contenedor:**

```
docker run -d --name finanzas-postgres -e POSTGRES_DB=finanzas -e POSTGRES_USER=finanzas -e POSTGRES_PASSWORD=finanzas -p 5432:5432 -v finanzas_pgdata:/var/lib/postgresql/data postgres:17
```

Ese comando ya crea la base `finanzas`, vacía.

**Si tienes el contenedor, pero borraste la base:**

```
docker exec finanzas-postgres psql -U finanzas -d postgres -c "CREATE DATABASE finanzas"
```

**En los dos casos, crea las tablas:**

```
docker cp db/finanzas-schema.sql finanzas-postgres:/var/tmp/schema.sql
docker exec finanzas-postgres psql -U finanzas -d finanzas -q -v ON_ERROR_STOP=1 -f //var/tmp/schema.sql
```

Es todo o nada: si algo falla, la base queda como estaba.

## 2. Saber qué versión tiene

```
docker exec finanzas-postgres psql -U finanzas -d finanzas -c "SELECT version, description, installed_on FROM flyway_schema_history ORDER BY installed_rank"
```

## 3. Actualizar una base que ya existe

Aplica, **en orden**, los archivos de `cambios/` posteriores a su versión. Por ejemplo, de la V17 a la V18:

```
docker cp db/cambios/V18__accent_color.sql finanzas-postgres:/var/tmp/cambio.sql
docker exec finanzas-postgres psql -U finanzas -d finanzas -q -v ON_ERROR_STOP=1 -f //var/tmp/cambio.sql
```

Si ese cambio ya estaba o falta el anterior, lo dice y no toca nada.

## 4. Vaciar los datos, o empezar otra vez

**Solo en desarrollo: no se puede deshacer.**

Vaciar las tablas y conservarlas:

```
docker cp db/limpiar-datos.sql finanzas-postgres:/var/tmp/limpiar.sql
docker exec finanzas-postgres psql -U finanzas -d finanzas -v ON_ERROR_STOP=1 -f //var/tmp/limpiar.sql
```

Borrar las tablas y volver a crearlas:

```
docker cp db/finanzas-reset.sql finanzas-postgres:/var/tmp/reset.sql
docker exec finanzas-postgres psql -U finanzas -d finanzas -v ON_ERROR_STOP=1 -f //var/tmp/reset.sql
```

Después repite «crea las tablas» de la sección 1.

Borrar la base entera, con el backend apagado:

```
docker exec finanzas-postgres psql -U finanzas -d postgres -c "DROP DATABASE finanzas"
```

Después sigue la sección 1 desde «pero borraste la base».

## 5. Cuando haya un cambio nuevo en las tablas

1. Agrega la migración siguiente en `src/main/resources/db/migration`, por ejemplo `V19__descripcion.sql`. Nunca edites una ya publicada.
2. Ejecuta `python db/generar.py`: actualiza `finanzas-schema.sql` y crea su archivo en `cambios/`.

`ManualDatabaseTest` falla si se olvida el paso 2: compara la base creada a mano con la del backend.

## 6. Bases muy antiguas

`cambios/V9__asset_contents.sql` es solo para una base creada con el script **antes del paso 9B**. Una base en la V9 sin la tabla `flyway_schema_history` se actualiza arrancando el backend, que la reconoce.
