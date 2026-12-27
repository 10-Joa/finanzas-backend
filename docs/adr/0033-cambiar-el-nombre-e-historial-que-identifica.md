# ADR 0033: Cambiar el nombre, y un historial que dice de cuál se trata

- Estado: aceptada (paso 26). Amplía la decisión 3 del ADR 0019.
- Contexto: al probar el historial, «cambió un movimiento» no decía cuál, y quien había escrito «Mi cuenta» como nombre no podía cambiarlo.
- Decisión 1: `PUT /me` cambia el nombre de quien tiene la sesión. El correo no se cambia ahí: identifica la cuenta y habría que confirmarlo otra vez.
- Decisión 2: el historial guarda el identificador de la persona, así que lo que hizo antes también sale con el nombre nuevo. El cambio de nombre no se anota: es de la persona, no de un espacio.
- Decisión 3: al editar, `changes` lleva también lo que identifica al objeto, con `before` y `after` iguales. Si tiene nombre o descripción, basta con eso y su cuenta, que da la moneda. Si no (un movimiento, un aporte, un límite), van su nota, tipo, fecha, monto, categoría, meta o mes.
- Decisión 4: va dentro de `changes` y no en un campo aparte, porque así no hace falta una migración. Quien lo lea distingue un cambio porque los dos valores son distintos.
- Consecuencia: lo que se corrigió antes de este paso sigue sin decir de cuál se trata.
