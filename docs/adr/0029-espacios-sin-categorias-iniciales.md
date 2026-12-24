# ADR 0029: Un espacio empieza sin categorías

- Estado: aceptada (paso 22). Reemplaza la decisión 5 del ADR 0009.
- Contexto: el servidor creaba 16 categorías en cada espacio. La persona dueña del proyecto quiere que cada quien elija las suyas y que no aparezca ninguna que no se pidió.
- Decisión 1: se elimina la creación automática: al crear el espacio, al arrancar y al listar. `GET /categories` puede devolver una lista vacía.
- Decisión 2: los ejemplos los ofrece la web y se crean con `POST /categories`.
- Decisión 3: «Proyectos» e «Intereses y comisiones» se siguen buscando por nombre y se crean al pagar un proyecto o una cuota con intereses, si no existen.
- Consecuencia: los espacios que ya existen conservan sus categorías. `WorkspaceCreatedEvent` se sigue publicando, aunque hoy nadie lo escucha.
