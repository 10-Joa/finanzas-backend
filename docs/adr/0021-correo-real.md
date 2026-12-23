# ADR 0021: Envío real de correos

- Estado: aceptada (paso 14).
- Decisión 1 (proveedor, no servidor propio): un servidor SMTP propio exige IP con reputación, DNS inverso y mantenimiento, y muchos servidores alquilados bloquean los puertos de correo. Es demasiado para dos tipos de correo.
- Decisión 2 (Gmail para probar, Resend al publicar): Gmail es gratis, sin dominio, y escribe a cualquiera, pero sale desde una cuenta personal. Resend necesita un dominio propio; sin él solo entrega al dueño de la cuenta. Los dos usan SMTP, así que cambiar es editar `MAIL_*`.
- Decisión 3 (SMTP y no la API del proveedor): el código no depende de ninguno.
- Decisión 4 (reintentos): hasta 2, solo para fallos pasajeros (red o respuesta 4xx). Un rechazo 5xx o una clave incorrecta no se repiten. Máximo 25 segundos en total.
- Decisión 5 (recuperar contraseña no espera al correo): la demora de la respuesta revelaría qué direcciones tienen cuenta. Un fallo solo se ve en el log.
- Decisión 6 (invitar sí espera): la dueña o el dueño necesita saber si salió. `emailSent` lo dice y, si es `false`, queda el enlace para compartir.
- Decisión 7 (`.env` local): el API lo lee al arrancar, está ignorado por git y no entra en la imagen de Docker. Las pruebas y `run-postman.sh` no lo usan, para no enviar nada de verdad.
- Consecuencias:
  - `emailSent: true` significa que el servidor aceptó el mensaje, no que llegó a la bandeja. Un rebote posterior no se detecta.
  - Si el API se apaga justo al recuperar una contraseña, ese correo se pierde: hay que pedirlo otra vez.
