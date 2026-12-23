# ADR 0022: Correcciones de la revisión de seguridad

- Estado: aceptada (paso 15). Origen: `docs/revision-backend-2026-12-23.md`.
- Decisión 1 (el intento de login se cuenta antes de comprobar la contraseña): contarlo después deja pasar cualquier cantidad de intentos simultáneos.
- Decisión 2 (reservar la fila y no usar versión): editar, confirmar, borrar y restaurar un movimiento lo bloquean con `FOR UPDATE`. Comparar versiones obligaría al cliente a enviarla y cambiaría el contrato. Si dos personas editan el mismo movimiento, gana la última, pero ya no se mezclan ni se pierden cambios de otra operación.
- Decisión 3 (cuentas): registrar reserva la cuenta con `FOR SHARE`, y borrarla o editarla con `FOR UPDATE`. Varios registros en la misma cuenta no se esperan entre sí.
- Decisión 4 (enlaces de recuperación): se consumen con un solo `UPDATE` condicionado. Cambiar la contraseña por cualquier vía anula los pendientes.
- Decisión 5 (límite de correos de invitación): 20 al día por persona y 3 por destinatario. Pasado el límite la invitación se crea igual con `emailSent: false`, porque el enlace se puede compartir a mano.
- Decisión 6 (importación): 50 MB descomprimidos en total, 1000 caracteres por celda, 5 millones por archivo, dos lecturas a la vez y 20 archivos cada 10 minutos por persona.
- Decisión 7 (claves de idempotencia internas): un cliente no puede enviar las que empiezan por `rule:` o `installment-`.
- Decisión 8 (CI): gitleaks revisa los archivos y Trivy las dependencias; una vulnerabilidad alta que ya tenga corrección detiene la CI. Las acciones se fijan por commit y Dependabot propone las versiones nuevas.
- Decisión 9 (compra de un plan de cuotas): borrarla con el plan activo responde 409. No se cancela el plan solo, porque se perderían las cuotas por un borrado hecho desde otra pantalla.
- Consecuencias:
  - Los límites siguen en memoria: valen para una sola instancia y se ponen a cero al reiniciar.
  - La CI puede fallar sin que nadie haya tocado el código, cuando se publique una vulnerabilidad nueva.
