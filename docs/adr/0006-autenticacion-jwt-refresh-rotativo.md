# ADR 0006: autenticación con JWT de vida corta y refresh token opaco con rotación

- Estado: aceptada. **Parcialmente reemplazada por el ADR 0007** (la firma HS256 pasó a RS256 y los access tokens ahora se pueden revocar)
- Decisión: el token de acceso es un JWT HS256 de 15 minutos; la sesión se renueva con un refresh token opaco de 30 días guardado solo como hash (SHA-256), que **rota** en cada uso. Reutilizar uno ya rotado cierra todas las sesiones del usuario.
- Seguridad global: todas las rutas exigen JWT salvo una lista corta de públicas. Los errores 401 y 403 salen como `problem+json` con `requestId`.
- Contraseñas: codificador delegante de Spring Security (hoy bcrypt) para poder migrar de algoritmo; de 8 caracteres a 72 bytes.
- Por qué HS256 y no RS256: un solo servicio emite y valida; la clave simétrica es suficiente y más simple. Si luego hay más servicios que validen, se pasa a RS256 con clave pública.
- Límites conocidos: el bloqueo por intentos es en memoria (una instancia) y los access tokens no se pueden revocar antes de vencer.
