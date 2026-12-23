# ADR 0012: Reglas recurrentes y job sin bloqueos

- Estado: aceptada. Aplica al módulo `recurring` (paso 6).
- Contexto: cada regla debe generar un movimiento al mes, sin duplicarlo aunque el job se repita, se corte a la mitad o corra en dos instancias; el job no tiene petición ni usuario.
- Decisión 1 (idempotencia en vez de bloqueo): el movimiento se registra con la clave `rule:{id}:{yyyy-MM}`, que ya tiene un índice único en `transactions`, y después `next_run` avanza con un `UPDATE` condicionado al valor leído. Si el proceso se corta entre los dos pasos, el reintento recibe el mismo movimiento y solo avanza. El plan proponía `FOR UPDATE SKIP LOCKED` o un bloqueo asesor: no hacen falta, y mantener una transacción abierta mientras `ledger` abre la suya podría agotar las conexiones.
- Decisión 2 (editar entre el corte y el reintento): si la clave ya existe con otros datos (`IDEMPOTENCY_KEY_REUSED`), ese mes ya se generó: se avanza sin crear otro.
- Decisión 3 (frecuencia): el job corre cada minuto, no una vez al día a hora fija. El día empieza a horas distintas en cada espacio, y así se pone al día solo tras un reinicio. Sin reglas pendientes es una consulta por índice. El intervalo es configurable.
- Decisión 4 (autor): el movimiento queda a nombre de la persona dueña del espacio (`WorkspaceOwnerAccess`). La tabla no guarda quién creó la regla, y esa persona podría haber salido del espacio.
- Decisión 5 (sin historia inventada): una regla nueva o reactivada empieza en el mes en curso. Los atrasos solo se recuperan si la regla estaba activa.
- Decisión 6 (referencias): al crear se comprueban cuenta y categoría con `LedgerFacade.checkReferences`. Una cuenta con reglas que aún generan no se puede borrar (409 `ACCOUNT_IN_USE`). Una categoría con reglas se archiva, y `registerScheduled` la sigue aceptando; antes de este paso se habría borrado y la regla habría dejado de generar.
- Decisión 7 (fallos): una regla que falla no detiene a las demás; se reintenta en cada ejecución y el log avisa una vez por motivo.
- Consecuencias: el movimiento aparece hasta un minuto después de crear la regla. Un fallo permanente solo se ve en el log: el contrato no tiene un campo para mostrarlo.
