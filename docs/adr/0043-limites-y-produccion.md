# ADR 0043: Límites de uso y perfil de producción

- Estado: aceptada (paso 31). Sale de la revisión interna y de los requisitos para publicar.
- Decisión 1: lo que se carga de una copia cumple los mismos topes que lo que se crea en la app (cuotas, tasas, largos y cantidad de fijos y planes). La copia se puede editar a mano.
- Decisión 2: un fijo con más de 24 meses de atraso **no** hace rechazar la copia: entra en pausa. Rechazarla dejaría inservible una copia vieja de verdad.
- Decisión 3: los fijos se generan espacio por espacio, con 12 meses por fijo en cada ejecución. Lo que falte sigue en la siguiente.
- Decisión 4: los trabajos pesados van por turnos (`Turns`) y quien no tiene sitio recibe un 429 al momento. Una cola escondería el problema y retendría memoria.
- Decisión 5: una descarga se escribe entera en disco antes de enviarse, para que quien la recibe despacio no retenga una conexión a la base.
- Decisión 6: sin conexiones libres se responde 503 `SERVICE_BUSY` en 5 segundos, en vez de esperar sin fin. Ninguna consulta pasa de 60 segundos, salvo las copias (5 minutos).
- Decisión 7: hasta 20 espacios propios por persona, 200 fijos y 500 compras en cuotas por espacio. Lo eligió la persona para los espacios.
- Decisión 8: una séptima parte de los correos del día se guarda para los avisos sin los que alguien podría perder sus datos, y se añade un recordatorio 3 días antes de eliminar una cuenta.
- Decisión 9: editar un movimiento puede llevar su `version`; si cambió, 409. Es opcional para no romper a los clientes anteriores.
- Decisión 10: el perfil `prod` no tiene valores por defecto y no arranca si falta algo o si algo es de desarrollo. Dice todo lo que falta de una vez.
- Decisión 11: dos usuarios en la base. El de las migraciones es dueño de las tablas; el del API solo lee y escribe datos.
- Decisión 12: la dirección de quien pide sale de `X-Forwarded-For`, contada desde la derecha según `TRUSTED_PROXIES`. No se usa el mecanismo de Spring porque toma el primer valor, que puede escribir cualquiera.
- Decisión 13: el correo puede salir por la API web de Brevo, porque hay servidores que no dejan salir SMTP. SMTP sigue siendo lo normal en local.
- Consecuencia: los límites y turnos viven en memoria y valen para una sola instancia, igual que los anteriores.
