# ADR 0027: Tipos de cuenta propios y nombres repetidos

- Estado: aceptada (paso 21). Cambia el ADR 0009.
- Contexto: no se podía tener «Interbank» como tarjeta y como ahorro, porque el nombre era único. Y «Banco» confundía: dice de quién es la cuenta, no qué clase de cuenta es. La persona dueña del proyecto pidió dejar pocos tipos y que cada quien añada los suyos.
- Decisión 1 (tipos): la app trae efectivo, cuenta de ahorro y tarjeta de crédito. Las cuentas `BANK` pasan a cuenta de ahorro en la migración V13.
- Decisión 2 (propios): cada espacio crea los suyos (`/account-types`). Son una etiqueta: sus cuentas son dinero que se tiene. La tarjeta es el único tipo con comportamiento y no se puede inventar otro igual.
- Decisión 3 (nombre): dos cuentas chocan solo si coinciden en nombre, tipo y moneda, archivadas incluidas. La moneda cuenta porque es común tener la misma cuenta en soles y en dólares.
- Decisión 4 (cambiar de tipo): con movimientos se puede pasar de un tipo a otro, menos desde o hacia tarjeta. Así se reclasifican las cuentas que eran «Banco».
- Decisión 5 (archivos): si un nombre se repite, el CSV escribe «Interbank (Cuenta de ahorro PEN)» y la importación lo entiende. Con el nombre solo, decide la moneda de la fila; si no basta, la fila explica qué escribir.
- Descartado: un tipo como texto libre en cada cuenta. Cambiar el nombre obligaría a editarlas todas y habría «Caja» y «caja».
- Consecuencia: `BANK` deja de ser válido en el contrato. El único cliente es `finanzas-web`, que se actualiza a la vez.
