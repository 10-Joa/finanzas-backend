# ADR 0019: Historial de cambios

- Estado: aceptada. Aplica a `audit` y a todos los módulos que escriben (paso 12).
- Decisión 1 (un solo evento): `EntityChangedEvent` lleva entidad, acción y los campos que cambiaron. Un evento distinto por entidad obligaría a `audit` a conocer todos los módulos.
- Decisión 2 (asíncrono, con reintentos): se guarda después de confirmar la operación. Un fallo del historial no impide registrar un gasto. A cambio, si el servidor se cae en ese instante, esa entrada se pierde.
- Decisión 3 (comparación automática): se comparan los `record` antes y después. Los campos con nombres de secreto se omiten siempre, y los correos de invitaciones van enmascarados.
- Decisión 4 (respuesta con `nextCursor`): el contrato devolvía un array, sin forma de pedir la página siguiente. Ahora devuelve `{ items, nextCursor }`, como los movimientos. Ningún cliente lo usaba todavía.
- Decisión 5 (una entrada por importación): miles de altas iguales taparían el resto.
- Consecuencias:
  - Lo ocurrido antes de este paso no aparece.
  - El historial no se borra ni se edita por el API.
