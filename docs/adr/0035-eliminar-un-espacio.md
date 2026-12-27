# ADR 0035: Eliminar un espacio, pasarlo o salir de él

- Estado: aceptada (paso 27). Amplía el ADR 0034.
- Contexto: un espacio solo desaparecía con la cuenta de su dueño. La persona pidió poder eliminarlo, y que salir de uno exija la contraseña.
- Decisión 1: eliminar un espacio sigue las reglas de la cuenta: contraseña, 14 días para arrepentirse, aviso a los miembros, invitaciones anuladas y borrado de verdad en cascada.
- Decisión 2: pasarlo a otro miembro es en el momento, no a los 14 días: no se borra nada y quien lo recibe puede devolverlo. Quien lo pasa sale. Lo que el dueño anterior hubiera decidido sobre él se olvida.
- Decisión 3: no se puede eliminar ni pasar el único espacio que le queda a la persona (`LAST_WORKSPACE`). Cuentan los compartidos, pero no los que ya se van a borrar.
- Decisión 4: `deletionReason` dice por qué se borra: lo eliminó su dueño (`SPACE`), eliminó su cuenta (`ACCOUNT`) o la persona elegida se fue (`NEW_OWNER_LEFT`).
- Decisión 5: los intentos de contraseña se cuentan juntos para todas estas acciones, 10 en 15 minutos, y acertar pone la cuenta a cero.
- Consecuencia: `DELETE /workspaces/{id}/members/{userId}` sigue permitiendo salir sin contraseña, para no romper el contrato. La web usa `POST /workspaces/{id}/leave`.
