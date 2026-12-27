# ADR 0038: Copia de seguridad de un espacio

- Estado: aceptada (paso 28). La pidió la persona.
- Contexto: el CSV solo lleva los movimientos y no devuelve el espacio. Hacía falta un archivo con todo, que se pudiera volver a cargar.
- Decisión 1: un archivo por espacio, y solo lo descarga su dueño. Lleva todo menos los miembros, las invitaciones, las importaciones y el historial. Quien pidió eliminar su cuenta también puede descargarlo.
- Decisión 2: cargar crea siempre un espacio nuevo, con ids nuevos. Nada de lo que existe se toca y la misma copia vale varias veces. Los movimientos quedan a nombre de quien carga: los demás miembros no vienen en la copia.
- Decisión 3: sustituir un espacio es crear el nuevo y dejar el anterior por eliminarse, con los 14 días de siempre para recuperarlo (ADR 0035). Vaciarlo y llenarlo de nuevo no tendría vuelta atrás. A cambio, sus miembros no pasan al nuevo: hay que invitarlos otra vez.
- Decisión 4: van también las filas borradas. Un pago borrado sigue diciendo que ese mes del fijo ya se generó; sin él, volvería a aparecer.
- Decisión 5: una línea JSON por fila, con los nombres de la base. Así se lee y se escribe sin tener el archivo entero en memoria, y la web muestra el resumen leyendo solo la primera línea. La última dice cuántas filas hay: una copia cortada se rechaza.
- Decisión 6: el archivo no va firmado. Firmarlo impediría cargarlo en otro servidor, que es justo cuando hace falta. A cambio no se confía en él: las tablas y columnas son una lista cerrada, el espacio y la persona los pone el servidor, y se comprueba cada valor. Se guarda en una sola transacción.
- Decisión 7: el archivo no va cifrado. La web lo avisa al descargarlo.
- Consecuencia: `BackupTable` repite las columnas de la base. Una migración que añada una tabla o columna tiene que decidir si va en la copia: `BackupTest` falla hasta entonces. Las copias antiguas no traerán la columna nueva, así que debe admitir que falte.
- Consecuencia: al cargar una copia antigua, los fijos registran los meses que faltan, como si la aplicación hubiera estado apagada.
