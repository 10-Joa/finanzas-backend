# ADR 0046: Fijos semanales y tarjeta en dos monedas

- Estado: aceptada (paso 34).
- Decisión 1: una regla se repite **cada mes** (`dayOfMonth`) o **cada semana** (`dayOfWeek`): uno de los dos, nunca ambos. Los semanales se anotan todas las semanas, así que un mes trae 4 o 5 y así cuentan los compromisos. La clave de cada vez es `rule:{id}:2026-12` o `rule:{id}:2026-W52`.
- Decisión 2: al pasar de una frecuencia a otra no se repite lo ya anotado: de mensual a semanal sigue el mes que viene si el de este mes ya salió.
- Decisión 3: la segunda moneda de una tarjeta es **otra cuenta** unida por `accounts.main_card_id`. Cada movimiento sigue en la moneda de su cuenta, y los saldos, reportes, tipos de cambio y cuotas funcionan sin cambios. Se descartó guardar la moneda en cada movimiento: obligaba a revisar todo lo que suma.
- Decisión 4: una tarjeta admite una moneda más. Las dos se llaman igual y se archivan, reactivan y borran juntas. El corte, el pago y el límite son los de la principal, y la segunda no se edita por su cuenta.
- Decisión 5: el estado de cuenta guarda también la parte en la otra moneda (`extraAmount`) y **lo que cobra el banco por todo** (`totalAmount`), en la moneda de la tarjeta. El API no calcula intereses: los trae ese total.
- Decisión 6: `POST /accounts/{id}/card-payments` registra a la vez el pago de cada deuda y los intereses. O todo o nada, y un reintento con la misma clave no paga dos veces. Los intereses son una compra de la tarjeta con la fecha del último corte: el banco los cobra en ese periodo.
- Decisión 7: se paga desde una cuenta en la moneda de la tarjeta. Con otra no se sabría cuánto costó cada parte. Desde una cuenta en dólares se puede pasar dinero a la segunda moneda con una transferencia normal.
- Decisión 8: `GET /accounts/{id}/card-months` calcula el historial al pedirlo, sin guardarlo: si se corrige un movimiento, cambia. Un pago es del último periodo cerrado; si en ese no había nada que pagar, es un adelanto del que está abierto.
- Consecuencia: el contrato añade tres rutas y varios campos opcionales. `dayOfMonth` deja de ser obligatorio en las reglas, también en la respuesta: una web anterior no sabe mostrar un fijo semanal. Backend y web se publican juntos.
- Consecuencia: al importar, «Visa» a secas es ambigua si la tarjeta tiene dos monedas. Decide la columna de moneda y, sin ella, el aviso dice cómo escribirla.
