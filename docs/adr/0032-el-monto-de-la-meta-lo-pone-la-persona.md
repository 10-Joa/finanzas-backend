# ADR 0032: El monto de la meta lo pone la persona

- Estado: aceptada (paso 25). Sustituye la decisión 6 del ADR 0015.
- Contexto: con una meta de 3,000, agregar «Pasajes 800» bajaba la meta a 800. Es lo mismo que pasaba con los proyectos (ADR 0031): los gastos son partes del monto, no lo reemplazan, y se van agregando poco a poco. Se le preguntó a la persona y eligió esta regla.
- Decisión 1: si la meta tiene monto manual, ese vale, haya o no rubros.
- Decisión 2: sin monto manual, vale la suma de los rubros. Así se puede empezar solo por ellos.
- Decisión 3: los rubros pueden sumar más que el monto. No se rechaza: la web lo avisa.
- Decisión 4: `Goal` lleva un campo nuevo, `targetFromItems`. `PUT` reemplaza la meta entera; sin saber de dónde sale el monto, quien edita solo el nombre lo enviaría de vuelta y la suma quedaría fija.
- Decisión 5: se calcula al leer, así que las metas ya creadas se corrigen solas, sin migración.
- Decisión 6 (nota de un aporte): al editar el movimiento de un aporte, el aporte copia también la nota. Antes la meta seguía enseñando la anterior. Si el movimiento conserva la nota que se le puso sola («Viaje · aporte»), el aporte sigue sin nota.
