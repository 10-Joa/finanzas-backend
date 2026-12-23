# ADR 0023: Confirmar el correo al registrarse

- Estado: aceptada (paso 16). Cierra SEC-10 de la revisión interna del 2026-12-23.
- Contexto: cualquiera podía registrarse con el correo de otra persona, ver quién la invitó y aceptar en su nombre.
- Decisión 1 (qué se bloquea): invitar, ver las invitaciones propias y aceptarlas. Las finanzas propias no: un correo que tarda no debe dejar a nadie fuera.
- Decisión 2 (confirmar exige la sesión de esa cuenta): si bastara el enlace, alguien podría registrarse con un correo ajeno y esperar a que su dueño pulse el botón sin pensarlo. A cambio, abrir el enlace en otro dispositivo pide iniciar sesión.
- Decisión 3 (aceptar una invitación no confirma): quien invita también conoce el enlace, así que no prueba que el buzón sea de quien acepta. Obliga a un segundo correo a quien llega por una invitación.
- Decisión 4 (recuperar la contraseña sí confirma): ese enlace solo llega al buzón. Además permite al dueño del correo recuperar una cuenta que otra persona creó con él: cambia la contraseña y cierra sus sesiones.
- Decisión 5 (el correo no lleva el nombre de la cuenta): lo escribe quien se registra, y serviría para mandar mensajes a desconocidos.
- Decisión 6 (límites): el enlace vale 24 horas (`VERIFICATION_TOKEN_TTL`) y se pueden pedir 5 correos al día.
- Decisión 7 (`EMAIL_VERIFICATION`): por defecto `true`. En `false` las cuentas nacen confirmadas y no sale el correo; solo para pruebas.
- Decisión 8 (cuentas existentes): quedan confirmadas, para no quitarles lo que ya usaban.
