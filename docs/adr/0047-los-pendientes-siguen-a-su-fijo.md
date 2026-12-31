# ADR 0047: Los movimientos por confirmar siguen a su fijo

- Estado: aceptada (paso 35). Cambia lo que se decidió en el paso 6: «editar una regla solo afecta a los movimientos futuros».
- Contexto: la persona creó un fijo como egreso, lo corrigió a ingreso y el pendiente ya generado seguía como egreso. Un pendiente todavía no movió ningún saldo: dejarlo con el dato equivocado solo invita a confirmarlo mal.
- Decisión 1: al editar una regla, sus movimientos `PLANNED` toman el tipo, el nombre, el monto, la cuenta y la categoría nuevos, en la misma transacción. La fecha no cambia. Los confirmados no se tocan.
- Decisión 2: lo corregido a mano en un pendiente se respeta, dato por dato: es lo que ya no coincide con lo que tenía la regla. Uno que nadie tocó (`version` 0) toma todo, aunque la regla se haya editado antes de este cambio.
- Decisión 3: si la regla cambia de tipo, la categoría corregida a mano se reemplaza, porque es del tipo anterior. Uno convertido en transferencia deja de seguir a la regla.
- Decisión 4: si la cuenta nueva está en otra moneda y no hay tipo de cambio, el pendiente se queda como estaba y la regla se guarda. Rechazar la edición dejaría a la persona sin poder corregirla.
- Decisión 5: borrar la regla sigue sin tocar nada.
- Consecuencia: una copia de seguridad no guarda `version`. En un espacio restaurado, un pendiente corregido a mano cuenta como no tocado.
- Corregido de paso: la copia perdía la clave de los fijos semanales (`rule:{id}:2026-W52`), así que en un espacio restaurado sus pendientes quedaban sueltos.
