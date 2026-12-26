# ADR 0015: Metas de ahorro: el aporte sigue a su transferencia

- Estado: aceptada. Aplica al módulo `savings` (paso 9A) y a `ledger.api`.
- Contexto: un aporte puede ser un simple apunte o una transferencia real. A diferencia de un pago de proyecto, no siempre hay movimiento, así que el aporte tiene su tabla y puede quedar distinto de la transferencia si alguien la corrige en Movimientos.
- Decisión 1 (sincronía): `ledger` avisa a los módulos al borrar un movimiento (ya existía) y ahora también al editarlo, con `TransactionUpdateParticipant`, dentro de la misma transacción. `savings` copia la fecha y el monto. Si el movimiento deja de ser una transferencia, vuelve a pendiente o la cuenta de ahorro queda en otra moneda o en una tarjeta, responde 400 y no se guarda nada.
- Decisión 2 (sentido): `fromAccountId` es siempre de donde sale el dinero, también en un retiro. Si la meta tiene cuenta vinculada y el sentido la contradice, 400.
- Decisión 3 (monedas): el monto del aporte va en la moneda de la meta y la cuenta de ahorro debe usarla. La otra cuenta puede tener otra; entonces hace falta `exchangeRate` (campo nuevo, opcional) o uno guardado.
- Decisión 4 (retiros): no se retira más de lo ahorrado. Se bloquea la meta y la suma se lee después, así que dos retiros a la vez no lo sobrepasan.
- Decisión 5 (idempotencia sin columna): `savings_contributions` no guarda la clave. El id del aporte se calcula con el espacio y la clave, y la clave primaria impide el duplicado. No hizo falta cambiar la base de datos.
- Decisión 6 (monto manual; **sustituida por el ADR 0032**): vale hasta que los rubros sumen algo, y se conserva por si se borran. Mismo criterio que los proyectos (ADR 0014).
- Decisión 7 (resumen): el total va en la moneda base con el último tipo de cambio. Una meta que no se puede convertir no hace fallar el resumen: su moneda se indica en `currenciesWithoutRate`.
- Decisión 8 (estado): lo cambia la persona. Llegar al 100 % no marca la meta como lograda.
- Consecuencias:
  - Corregir o borrar un aporte antiguo desde Movimientos puede dejar el ahorrado en negativo si ya hubo retiros; el límite solo se comprueba al registrar.
  - Al corregir una transferencia no se comprueba su sentido contra la cuenta vinculada, porque la meta pudo cambiar de cuenta después.
  - Un reintento con la misma `Idempotency-Key` después de haber corregido el monto o la fecha responde 409, no un duplicado.
  - Restaurar movimientos (paso 13) deberá decidir qué pasa con el aporte borrado.
