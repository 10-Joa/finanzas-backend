# ADR 0037: Pasar un espacio a alguien de fuera

- Estado: aceptada (paso 27). Amplía los ADR 0034 y 0035.
- Contexto: un espacio solo podía pasar a uno de sus miembros. Para dárselo a otra persona había que invitarla antes, esperar a que aceptara y luego pasárselo. Quien está solo en su espacio no podía dárselo a nadie al eliminar su cuenta.
- Decisión 1: es una invitación de siempre, con el rol `OWNER`: mismo enlace de un solo uso, mismo correo obligatorio, mismos límites de envío. Nadie recibe un espacio sin aceptarlo.
- Decisión 2: al eliminar la cuenta (`action: INVITE`), quien acepta entra como editor y queda como la persona elegida. Desde ahí vale todo lo del ADR 0034: si se va, el dueño se entera y tiene 3 días.
- Decisión 3: mientras no acepte, el espacio tiene fecha de borrado, con `NEW_OWNER_PENDING`. Los demás miembros deben saberlo: si nadie acepta, se borra. La invitación vale hasta ese día, y se mueve con él.
- Decisión 4: si rechaza, cuenta como que la persona elegida se fue: correo al dueño y al menos 3 días para elegir a otra.
- Decisión 5: elegir otra cosa o recuperar la cuenta anula la invitación. Si ya la había aceptado, sigue en el espacio como editor: el dueño puede quitarle.
- Decisión 6: si ese correo no sale, no se guarda nada (`INVITATION_NOT_SENT`). Al dueño se le cierra la sesión y nadie vería el enlace: el espacio acabaría borrado sin que lo supiera. Se envía lo último, con todo lo demás ya comprobado.
- Decisión 7: al pasar solo un espacio (`POST /workspaces/{id}/invitations` con `OWNER`), sigue siendo suyo hasta que la otra persona acepte. Entonces sale de él, como al pasarlo a un miembro. Pide la contraseña, no vale para el único espacio y solo sirve la última que se envió. Aquí sí ve el enlace, y puede compartirlo de otra forma.
- Decisión 8: al aceptar se comprueba que quien invitó siga siendo el dueño, con su fila reservada: no puede pasarlo a otra persona ni eliminarse a la vez.
- Decisión 9: quien elimina su cuenta puede dejar varios espacios a la misma persona con **una sola invitación**: un correo, un enlace y una respuesta por todos (`otherWorkspaces` dice cuáles). Se guarda una fila por espacio; solo la primera lleva el token que se envía. Un correo por espacio agotaría el límite diario a partir del cuarto. Al pasar solo un espacio, cada invitación va por su cuenta.
- Consecuencia: una invitación de este tipo da un espacio con todos sus datos a quien tenga ese correo. Por eso exige la contraseña de quien la envía y el correo confirmado de quien la acepta.
