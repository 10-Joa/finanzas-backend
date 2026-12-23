# Base de datos

Scripts para crear la base de forma manual en desarrollo (equivalen a las migraciones V1 a V9):

| Archivo | Para qué |
|---|---|
| `finanzas-schema.sql` | Crea las 27 tablas dentro de la base `finanzas` (esquema `public`). Corre en una transacción |
| `V9__asset_contents.sql` | Agrega la tabla de las fotos a una base creada **antes del paso 9B**, sin tocar los datos |
| `finanzas-reset.sql` | **Borra** el esquema `public` completo (tablas y datos) y lo deja vacío. Solo desarrollo |

```bash
docker cp db/finanzas-schema.sql finanzas-postgres:/tmp/finanzas-schema.sql
docker exec finanzas-postgres psql -U finanzas -d finanzas -v ON_ERROR_STOP=1 -f /tmp/finanzas-schema.sql
```

Cuando se adopte Flyway: copiar el esquema como migraciones en `src/main/resources/db/migration` y configurar `baseline-on-migrate: true` con `baseline-version: 9`.
