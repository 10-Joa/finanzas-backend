# ADR 0014: Proyectos: los pagos son movimientos y ledger comprueba el vínculo

- Estado: aceptada. Aplica al módulo `projects` (paso 8) y a `ledger.api`.
- Contexto: un pago de proyecto debe verse también en Semana, Resumen y Reportes sin duplicarse, y se puede registrar desde Proyectos o desde `POST /transactions`.
- Decisión 1 (sin tabla de pagos): el pago es un egreso de `ledger` con `projectId` y `projectItemId`. Lo pagado y los estados se calculan al leer, así que editar, borrar o confirmar un movimiento los corrige solo.
- Decisión 2 (vínculo comprobado): la base de datos solo garantiza que el proyecto y el trabajo existan en el espacio. Desde `/transactions` se podía vincular un trabajo de otro proyecto o algo ya borrado. `ledger` llama a `ProjectLinkValidator`, que implementa `projects`, dentro de la transacción que guarda.
- Decisión 3 (bloqueos): borrar toma `FOR UPDATE` sobre el proyecto y vincular `FOR KEY SHARE`. Varios pagos a la vez no se estorban, pero ninguno queda en un proyecto recién borrado.
- Decisión 4 (presupuesto manual; **sustituida por el ADR 0031**): el plan decía que con trabajos manda siempre su suma. Al agregar el primero sin presupuesto, un proyecto de 15,000 pasaba a 0. El total manual vale hasta que algún trabajo tenga presupuesto.
- Decisión 5 (trabajo sin presupuesto): la columna no admite nulos, así que 0 significa «sin presupuesto». Con algo pagado es `PAID`: no hay nada que exceder.
- Decisión 6 (lo programado también impide borrar): si no, quedarían pagos pendientes de un proyecto que ya no existe.
- Decisión 7 (pago sin transacción propia): `POST …/payments` registra un solo movimiento y deja que `ledger` abra la suya. Con otra por fuera, un reintento simultáneo con la misma `Idempotency-Key` no podría leer el original tras el rechazo del índice único. El plan de pagos sí usa una, porque guarda varios.
- Consecuencias: solo los egresos cuentan como pagado; un ingreso vinculado (una devolución) no lo descuenta. Restaurar movimientos (paso 13) deberá volver a comprobar el vínculo.
