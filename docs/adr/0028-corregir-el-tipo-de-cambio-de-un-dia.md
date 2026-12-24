# ADR 0028: Corregir el tipo de cambio de un día

- Estado: aceptada (paso 22). Cierra la decisión abierta del ADR 0010.
- Contexto: solo se admitía un tipo de cambio manual por par y día, y el segundo era 409. Si la persona escribía otro el mismo día, se seguía proponiendo el primero, y con él se sumaba el total.
- Decisión 1: `PUT /exchange-rates` guarda el de ese par y día o reemplaza su valor. Gana el último que se escribe.
- Decisión 2: los movimientos ya registrados no cambian. Cada uno lleva su propio tipo de cambio.
- Decisión 3: `POST` sigue igual, con su 409. Es un cambio aditivo: la web anterior funciona con este backend.
- Descartado: que registrar un movimiento guarde su tipo de cambio sin pedirlo. También afectaría a importaciones, recurrentes y cuotas.
- Descartado: admitir varios por día. No aporta nada: solo importa el último.
