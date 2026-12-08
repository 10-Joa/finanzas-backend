# ADR 0005: los tokens viajan en el cuerpo, nunca en la ruta

- Estado: aceptada
- Decisión: los tokens de invitación y de recuperación de contraseña se envían en el cuerpo (`POST /invitations/preview|accept|decline`, `POST /auth/reset-password`). Los enlaces de correo y WhatsApp llevan el token en el fragmento (`#token=...`), que el navegador no envía al servidor; el frontend lo lee y lo manda en el cuerpo.
- Razón: las URL terminan en logs, proxies, historial y `Referer`; el cuerpo no.
- Defensa adicional: token aleatorio largo, guardado como hash, un solo uso, caducidad, y aceptar exige sesión con el mismo correo de la invitación.
