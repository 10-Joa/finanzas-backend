# Base de datos

Las tablas las crea y actualiza **Flyway** al arrancar el API, con las migraciones de `src/main/resources/db/migration`. No hay que ejecutar nada a mano.

- **Base vacía:** se crea entera (V1 a V10).
- **Base creada antes con `finanzas-schema.sql`:** se reconoce como V9 y solo recibe lo nuevo. Los datos se conservan. Si es anterior al paso 9B, ejecuta antes `V9__asset_contents.sql`.
- **Un cambio nuevo:** agrega `V11__descripcion.sql`. Nunca edites una migración ya publicada.

| Archivo | Para qué |
|---|---|
| `finanzas-schema.sql` | Las 27 tablas tal como estaban en la V9. Se conserva como referencia; ya no se actualiza |
| `V9__asset_contents.sql` | Agrega la tabla de las fotos a una base creada **antes del paso 9B** |
| `limpiar-datos.sql` | **Vacía** todas las tablas y conserva su estructura, para probar con datos limpios. Solo desarrollo |
| `finanzas-reset.sql` | **Borra** el esquema `public` completo (tablas y datos). Al arrancar, el API lo vuelve a crear. Solo desarrollo |
