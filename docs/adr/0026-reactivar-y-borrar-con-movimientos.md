# ADR 0026: Reactivar una cuenta o borrarla con sus movimientos

- Estado: aceptada (paso 20). Amplía el ADR 0009.
- Contexto: una cuenta con movimientos se archiva al eliminarla. No se podía recuperar y su nombre quedaba ocupado, así que tampoco se podía empezar otra «Interbank» desde cero. La persona dueña del proyecto pidió que decida quien usa la app.
- Decisión 1 (reactivar): `POST …/restore` en cuentas y categorías. Una operación aparte, y no un campo `archived` en el `PUT`, para no tener que reenviar todos los datos ni archivar por descuido.
- Decisión 2 (borrar del todo): `DELETE /accounts/{id}?withTransactions=true` borra la cuenta y sus movimientos en una sola transacción. Cada uno se borra como si se hiciera a mano: queda en el historial y avisa a cuotas y metas.
- Decisión 3 (solo el dueño): borra de golpe lo que registraron todos los miembros, y desde la app no se deshace.
- Decisión 4 (avisar antes): `GET …/deletion-preview` dice cuántos movimientos son y cuánto cambia el saldo de las demás cuentas. Las transferencias se borran enteras: dejar una sola mitad inventaría dinero.
- Decisión 5 (categorías): solo se reactivan. Borrar los movimientos de una categoría cambiaría los saldos de las cuentas.
- Descartado: liberar el nombre al archivar (al reactivar podría haber dos iguales) y vaciar una cuenta conservándola (borrarla y crearla de nuevo da lo mismo).
- Consecuencia: es un borrado lógico. Las filas siguen en la base de datos, pero la app no ofrece recuperarlas.
