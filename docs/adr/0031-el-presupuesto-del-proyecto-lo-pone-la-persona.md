# ADR 0031: El presupuesto del proyecto lo pone la persona

- Estado: aceptada (paso 24). Sustituye la decisión 4 del ADR 0014.
- Contexto: con un proyecto de 1,500, agregar un trabajo de 400 bajaba el presupuesto a 400. Si ya se habían pagado 500 de adelanto, el proyecto aparecía pagado de más. Los trabajos son partes del proyecto, no lo reemplazan, y se van agregando poco a poco.
- Decisión 1: si el proyecto tiene total manual (`budgetTotal` mayor que 0), ese es su presupuesto, haya o no trabajos.
- Decisión 2: sin total manual, el presupuesto es la suma de los trabajos. Así se puede empezar solo por ellos.
- Decisión 3: los trabajos pueden sumar más que el total. No se rechaza: la web lo avisa y la persona decide si sube el presupuesto.
- Decisión 4: la forma del contrato no cambia; cambia cómo se calculan `budget` y `remaining` en `GET /projects/{projectId}/summary`. Se calcula al leer, así que los proyectos ya creados se corrigen solos, sin migración.
