# ADR 0040: El color de la app se guarda en la cuenta

- Estado: aceptada (paso 29). La pidió la persona.
- Contexto: quiere elegir el color con el que ve la app y encontrarlo igual en la computadora y en el celular.
- Decisión 1: columna `users.accent_color` (V18) y `PUT /me/appearance`. Va aparte de `PUT /me` porque allí el nombre es obligatorio: cambiar el color no debe exigir enviarlo.
- Decisión 2: se guarda el nombre del color (`BLUE`), no su tono. Los tonos los pone la interfaz, que comprueba que se lean bien. Con un color libre habría botones ilegibles.
- Decisión 3: claro u oscuro no se guarda en la cuenta: depende del equipo y de la hora.
- Decisión 4: no se anota en el historial: es de la persona, no de un espacio.
- Consecuencia: un color nuevo necesita una migración, porque la columna solo admite los de la lista.
