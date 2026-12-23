# ADR 0017: Reportes completos, compromisos y CSV

- Estado: aceptada. Aplica al módulo `reports` (paso 10). Amplía el ADR 0011.
- Contexto: la pantalla Reportes compara categorías con su promedio, anticipa pagos y descarga los movimientos. Esos datos están en `ledger`, `installments` y `recurring`.
- Decisión 1 (el pago de tarjetas es una fila): con el criterio «al pagar», una transferencia a la tarjeta es un egreso sin categoría. Si no apareciera, la suma por categoría no coincidiría con los egresos del mes. En qué se gastó está en `card-purchases-by-category`.
- Decisión 2 (promedio): los 6 meses inmediatamente anteriores a `from`, siempre entre 6, aunque haya meses sin gasto. No se ajusta a rangos de más de un mes: el contrato define la variación contra un promedio mensual.
- Decisión 3 (compromisos): es dinero que saldrá, así que no depende del criterio de tarjetas. Cuentan las cuotas pendientes, los `PLANNED` que son egreso o pago de tarjeta y las reglas de egreso. El mes en curso entra completo, también lo que venció este mes y sigue sin pagar.
- Decisión 4 (no contar dos veces una regla): se comprueba la clave de idempotencia del movimiento generado, no solo `next_run`, porque editar una regla puede devolverla a un mes que ya generó. Acopla el SQL al formato de `RecurringRule.idempotencyKey`, igual que ya se acopla a las columnas.
- Decisión 5 (falta un tipo de cambio): se responde 422 `EXCHANGE_RATE_REQUIRED`. Un total al que le falta un pago, sin avisar, es peor que un error que dice qué registrar.
- Decisión 6 (CSV): se transmite a medida que se lee. Separador coma y punto decimal, como en Perú, con BOM para que Excel reconozca las tildes. Los textos que parecen fórmulas llevan un apóstrofo delante. Se añadió la columna «cuenta destino», porque sin ella una transferencia no dice a dónde fue.
- Consecuencias:
  - Si se programa a mano el pago de una tarjeta que tiene cuotas pendientes, los compromisos suman las dos cosas. Es un estimado y no hay forma de saber qué cubre ese pago.
  - Lo vencido en meses anteriores no aparece en compromisos.
  - Mientras dura una descarga se ocupa una conexión a la base de datos.
  - Si la base de datos falla a mitad de una descarga, el archivo se corta: ya se había respondido 200.
