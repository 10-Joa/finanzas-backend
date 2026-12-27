# ADR 0039: Las cuotas van dentro del pago de la tarjeta

- Estado: aceptada (ampliación del paso 28). La pidió la persona.
- Contexto: se podía pagar cada cuota por separado y, además, pagar la tarjeta entera. El banco cobra una sola vez, con las cuotas dentro. Quien hacía las dos cosas anotaba el dinero dos veces.
- Decisión 1: marcar una cuota (`PUT …/installments/{number}/paid`) solo cambia su estado. El dinero lo mueve el pago de la tarjeta, que es una transferencia normal.
- Decisión 2: la cuota puede guardar qué pago la incluyó (`paymentTransactionId`). Un pago puede incluir varias. Si se borra, todas vuelven a pendientes.
- Decisión 3: si el banco cobró más que el capital, la diferencia se anota como egreso **en la tarjeta**, en «Intereses y comisiones». Sin ese cargo, la tarjeta quedaría con más pagado que comprado. Volver a pendiente lo borra.
- Decisión 4: `POST …/pay` se conserva, porque el contrato solo crece. Las cuotas pagadas así dicen `paidSeparately: true` y se deshacen borrando su movimiento, como antes.
- Descartado: convertir las cuotas ya pagadas al modelo nuevo. Cambiaría saldos que la persona ya revisó.
- Consecuencia: marcar una cuota no comprueba que la tarjeta se haya pagado. Es una anotación de la persona.
