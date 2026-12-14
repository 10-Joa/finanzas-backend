# ADR 0007: JWT con RS256 (RSA 2048) y access tokens ligados a la sesión

- Estado: aceptada. Reemplaza lo dicho en el ADR 0006 sobre HS256 y sobre la no revocación de access tokens.
- Contexto: con HS256 el mismo secreto firma y verifica, así que cualquiera que pueda verificar podría emitir tokens. Además, tras renovar o cerrar sesión, el access token anterior seguía sirviendo hasta vencer.
- Decisión 1 (firma): RS256 con un par RSA de 2048 bits. La privada firma (solo el backend); la pública verifica. Claves en archivos PEM (PKCS#8 y X.509); el encabezado del JWT lleva el `kid`. En desarrollo se generan solas si faltan; en producción deben venir de los secretos y el API no arranca sin ellas.
- Decisión 2 (revocación): cada access token lleva `sid`, el id de su refresh token. En cada petición se comprueba, por clave primaria, que esa sesión no esté anulada. Renovar, cerrar sesión, cambiar o restablecer la contraseña y la detección de reutilización anulan las sesiones y, con ellas, sus access tokens, de inmediato.
- Consecuencias: una consulta indexada por petición autenticada (se puede poner una caché corta si hace falta). A cambio, la revocación es inmediata y las sesiones de otros dispositivos no se afectan.
- Nota: el SHA-256 con el que se guardan los refresh tokens y los tokens de recuperación es solo un hash de búsqueda; no tiene relación con la firma del JWT.
