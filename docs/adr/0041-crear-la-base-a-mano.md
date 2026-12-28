# ADR 0041: La base se puede crear a mano, sin el backend

- Estado: aceptada (paso 29). La pidió la persona.
- Contexto: solo el backend sabía crear la base completa. `db/finanzas-schema.sql` se había quedado en la V9.
- Decisión 1: Flyway se queda, y `db/` permite crear la base desde cero o aplicar cada cambio a mano. La guía es `db/README.md`.
- Decisión 2: los scripts rellenan `flyway_schema_history` igual que Flyway, con sus sumas de comprobación. Así se pueden mezclar las dos maneras sin que el backend repita nada.
- Decisión 3: los escribe `db/generar.py` a partir de las migraciones. Escritos a mano, acabarían diciendo otra cosa.
- Decisión 4: `ManualDatabaseTest` crea y actualiza bases con los scripts y las compara con la del backend. Falla si se añade una migración y no se generan.
- Consecuencia: cada migración nueva exige ejecutar `python db/generar.py`.
