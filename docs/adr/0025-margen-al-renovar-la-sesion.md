# ADR 0025: Margen al renovar la sesión y campos obligatorios en el contrato

- Estado: aceptada (paso 18). Precisa los ADR 0006 y 0007.
- Contexto: el refresh token sirve una vez y reutilizarlo cierra todas las sesiones. En el celular, el servidor puede renovar y la respuesta perderse: la app solo tiene el token anterior y, al repetir, la persona quedaba fuera en todos sus dispositivos.
- Decisión 1 (margen): durante 60 segundos desde la renovación se acepta repetirla con el token anterior. Se anula la sesión que no llegó y se entrega otra, que conserva su inicio.
- Decisión 2 (condición): solo si el token nuevo no se ha usado ni cerrado. Si ya se renovó con él, alguien lo recibió y el anterior es una copia: se cierran todas las sesiones, aunque haya pasado un segundo.
- Decisión 3 (sin alargar): los 60 segundos cuentan desde la primera renovación, por muchas veces que se repita.
- Decisión 4 (contrato): las respuestas marcan en `required` los campos que vienen siempre, comprobados contra los DTO y las reglas del dominio. `detail` y `requestId` de los errores quedan opcionales a propósito: un proxy puede responder sin ellos.
- Descartado: devolver el mismo token nuevo (solo se guarda su hash) y no dar margen y resolverlo en la app (no puede saber si el servidor llegó a renovar).
- Consecuencias:
  - Quien robe un refresh token recién usado tiene hasta 60 segundos para canjearlo. Se descubre en cuanto la otra parte renueva con el suyo, y se cierra todo.
  - Dos pestañas que renuevan a la vez con el mismo token ya no cierran las sesiones, pero solo vale la última respuesta. El frontend debe seguir coordinándolas.
