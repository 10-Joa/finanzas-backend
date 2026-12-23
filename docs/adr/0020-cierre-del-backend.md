# ADR 0020: Cierre del backend

- Estado: aceptada (paso 13). El envío real de correos queda para el paso 14.
- Decisión 1 (Flyway al arrancar): `baseline-version: 9` respeta las bases creadas a mano. Una sola instancia, así que no hace falta un paso de migración aparte.
- Decisión 2 (sin JWKS ni rotación con dos claves): solo este API valida sus tokens. Si se cambia la clave, el access token falla con 401 y el cliente renueva con su refresh token, que no depende de ella.
- Decisión 3 (límites en memoria): evitan sumar Redis para una instancia. Se pierden al reiniciar. Con varias instancias habría que compartirlos.
- Decisión 4 (IP detrás del proxy): el perfil `prod` confía en `X-Forwarded-For`, así que el puerto del API no debe publicarse. En `deploy/` solo sale Caddy, que descarta la cabecera que envíe el cliente.
- Decisión 5 (no se purga lo borrado): un movimiento borrado puede restaurarse y lo citan cuotas, aportes e importaciones. Ocupa poco. Solo se limpian sesiones, enlaces vencidos e importaciones sin confirmar.
- Decisión 6 (restaurar): vuelve tal como estaba, aunque su cuenta esté archivada. No se permite si el movimiento era de una cuota, un aporte o una importación deshecha, porque lo otro ya cambió.
- Decisión 7 (sesiones): máximo 5; al abrir otra se cierra la que lleva más tiempo sin usarse. No se guarda la IP.
- Consecuencias:
  - Quien comparte una conexión comparte el límite de 30 peticiones cada 10 minutos por ruta.
  - Salud y métricas van en el puerto 8081, sin autenticación: no debe publicarse.
- Nota (paso 15): los archivos de despliegue y el perfil `prod` se retiraron del proyecto; se rehacen al publicar con estos mismos criterios.
