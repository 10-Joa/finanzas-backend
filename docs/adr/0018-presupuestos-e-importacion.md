# ADR 0018: Presupuestos e importación de movimientos

- Estado: aceptada. Aplica a `budgets` e `imports` (paso 11).
- Contexto: el contrato dejaba sin definir qué columnas trae el archivo y cómo se leen.
- Decisión 1 (columnas por nombre): la cabecera dice qué es cada columna, en español o inglés y en cualquier orden. Así el CSV exportado por la app se puede importar tal cual. No hay parámetro de mapeo: renombrar una cabecera es más simple que configurarlo.
- Decisión 2 (se analiza al subir): el lote nace `PREVIEWED` y se guardan las filas, no el archivo. `UPLOADED` y `FAILED` quedan sin uso.
- Decisión 3 (montos ambiguos): `1.234` no dice si son miles o decimales, así que se marca como error. `1,234` se lee como mil doscientos treinta y cuatro, como en Perú.
- Decisión 4 (duplicados): misma fecha, monto y nota que un movimiento existente, como dice el contrato. Dos filas iguales dentro del archivo no se marcan: dos pasajes del mismo precio en un día son normales.
- Decisión 5 (confirmar vuelve a comprobar): entre la vista previa y la confirmación pudo archivarse una cuenta. Se crean todas las filas válidas o ninguna.
- Decisión 6 (Excel sin librería): Apache POI añade unos 20 MB para leer una tabla simple. Un lector propio de la primera hoja basta, y limita lo que ocupa al descomprimirse.
- Consecuencias:
  - No se leen `.xls` antiguos ni las demás hojas.
  - Una categoría o cuenta que no existe es un error de la fila; no se crea sola.
  - La columna «proyecto» del CSV exportado se ignora: un pago de proyecto necesita su trabajo.
