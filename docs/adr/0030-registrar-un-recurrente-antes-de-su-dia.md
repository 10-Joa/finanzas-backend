# ADR 0030: Registrar un recurrente antes de su día

- Estado: aceptada (paso 23).
- Contexto: un sueldo o un pago se adelanta por un feriado. Si la persona lo anotaba a mano, el job volvía a generar ese mes.
- Decisión 1: `POST /recurring-rules/{ruleId}/register` crea el movimiento con la fecha y el monto reales y pasa la regla al mes siguiente, todo en una transacción.
- Decisión 2: usa la misma clave que el job, `rule:{id}:{yyyy-MM}`, y reserva la regla. Aunque coincidan, ese mes queda una sola vez.
- Decisión 3: se envía `dueDate`, la fecha que la persona ve. Si ya no es la próxima, 409 `OCCURRENCE_NOT_PENDING`: un reintento no registra el mes siguiente.
- Decisión 4: borrar después el movimiento no devuelve ese mes a la regla, igual que con los que genera el job.
- Decisión 5: no comprueba el saldo, como el resto de movimientos. Eso lo hace la web.
- Descartado: dejar que el cliente envíe claves `rule:`. Están reservadas para que nadie bloquee un mes ajeno.
