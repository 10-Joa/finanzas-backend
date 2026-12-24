# ADR 0024: Correcciones de la segunda revisión

- Estado: aceptada (paso 17). Origen: segunda revisión interna del 2026-12-23.
- Decisión 1 (importación): un CSV admite 500 000 celdas, las mismas que un Excel, y se cuentan antes de leerlo. Hay 4 archivos en memoria a la vez entre todas las personas; el siguiente recibe 429 con `Retry-After: 10`. El turno se pide con el archivo ya recibido, para que una conexión lenta no lo ocupe. Lo descomprimido de un Excel baja de 50 a 25 MB (cambia la decisión 6 del ADR 0022).
- Decisión 2 (sesiones y contraseña): iniciar sesión, renovarla, cerrar las demás y cambiar la contraseña reservan antes la fila del usuario. Así ninguna sesión que se esté abriendo escapa del cierre. Siempre en el mismo orden, primero el usuario y después sus sesiones, para que no se bloqueen entre sí.
- Decisión 3 (correo de recuperación): saluda sin el nombre de la cuenta, por lo mismo que el de confirmación (ADR 0023, decisión 5).
- Decisión 4 (cupo de correos): 70 confirmaciones e invitaciones al día entre todas las personas (`DAILY_EMAILS`), por debajo del tope del proveedor. La recuperación de contraseña no lo gasta. Agotado, la cuenta o la invitación se crean igual, sin correo.
- Decisión 5 (registros): 10 cuentas por hora desde una misma dirección IP (`RATE_LIMIT_MAX_REGISTRATIONS`). Una red móvil puede compartir la dirección entre muchas personas; por eso no es menor.
- Decisión 6 (bloqueo del inicio de sesión): restablecer la contraseña lo quita, y cambiarla desde Ajustes también (paso 19): hay que tener la sesión abierta y saber la actual. Se acepta que alguien pueda bloquear a otra persona fallando a propósito: contar también por IP permitiría adivinar contraseñas desde muchas direcciones.
- Decisión 7 (compra de un plan de cuotas): no se borra mientras exista el plan, aunque esté terminado (cambia la decisión 9 del ADR 0022). Si se borrara, deshacer un pago dejaría el plan activo y sin su compra.
- Decisión 8 (cuentas): `LedgerFacade.findAccount` y `checkReferences` reservan la cuenta. Quien guarde algo sobre ella debe hacerlo en la misma transacción.
- Consecuencias:
  - Alguien con muchas direcciones IP puede gastar el cupo del día. Las cuentas nuevas se confirman entonces pidiendo otro correo al día siguiente o recuperando la contraseña.
  - Los límites siguen en memoria: valen para una sola instancia.
