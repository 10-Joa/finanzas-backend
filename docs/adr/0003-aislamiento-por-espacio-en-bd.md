# ADR 0003: aislamiento de espacios reforzado en la base de datos

- Estado: aceptada
- Decisión: toda tabla de negocio lleva `workspace_id` y `UNIQUE (id, workspace_id)`. Las relaciones usan claves foráneas compuestas `(columna_id, workspace_id)`, por lo que la base rechaza mezclar datos de espacios distintos aunque falle la capa de aplicación.
- Complemento en código: todo puerto de repositorio exige `WorkspaceId`.
- Futuro opcional: Row Level Security de PostgreSQL como defensa adicional.
