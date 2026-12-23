# ADR 0013: Compras en cuotas: capital, interés y cómo deshacer un pago

- Estado: aceptada. Aplica al módulo `installments` (paso 7) y a `ledger.api`.
- Contexto: una compra en cuotas es un solo egreso en la tarjeta; cada cuota es dinero que va del banco a la tarjeta, a veces con interés, y a veces en otra moneda.
- Decisión 1 (a la tarjeta va el capital): el plan decía transferir el monto estimado. Sin interés es lo mismo, pero con interés el estimado lo incluye y la tarjeta terminaría con más pagado que comprado. Se transfiere hasta el capital de la cuota y el resto es un egreso en «Intereses y comisiones», como ya decía `01-BD.md`. La deuda de la compra termina en cero.
- Decisión 2 (pagar menos): se transfiere lo pagado y la cuota queda pagada; la diferencia sigue como deuda de la tarjeta.
- Decisión 3 (todo o nada): la cuota y sus movimientos se guardan en una transacción. `ledger` publicaba su evento al terminar la suya, que ahora puede estar dentro de otra: con `TransactionRunner.afterCommit` sale solo cuando se confirma la de fuera.
- Decisión 4 (bloqueo): pagar bloquea la fila del plan. Aquí sí conviene, al contrario que en las reglas recurrentes (ADR 0012): dos personas pueden pagar la misma cuota a la vez con datos distintos.
- Decisión 5 (deshacer): el contrato no tiene cómo anular un pago. Borrar su movimiento reabre la cuota y borra el egreso de intereses, dentro de la misma transacción (`TransactionDeletionParticipant`). Sin esto, un pago equivocado no tendría arreglo y el plan ya no se podría borrar.
- Decisión 6 (otra moneda): campo opcional `exchangeRate` en el pago. Sin él no se podría pagar una tarjeta en dólares desde una cuenta en soles.
- Decisión 7 (cuota aproximada): el banco suele dar «unos 603 al mes», no la tasa. `estimatedInstallment` guarda ese dato como estimado de todas las cuotas, sin tocar el reparto del capital. El interés de cada mes es la resta entre lo pagado y el capital de la cuota.
- Decisión 8 (moneda y tipo de una cuenta en uso): cambiarlos cuando la usa un plan o una regla recurrente responde 409 `ACCOUNT_IN_USE`; antes solo se comprobaban los movimientos.
- Decisión 9 (sin guardar el capital por cuota): se recalcula a partir del plan, que no cambia. Si algún día cambia la fórmula, los planes existentes deberán conservar la suya.
- Consecuencias: editar el movimiento de un pago no cambia la cuota. Cuando exista la restauración de movimientos (paso 13), restaurar un pago deberá volver a marcar su cuota.
