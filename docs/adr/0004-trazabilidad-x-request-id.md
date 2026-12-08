# ADR 0004: trazabilidad con X-Request-Id

- Estado: aceptada
- Contexto: hace falta reconstruir qué pasó en una petición cuando hay un error o una auditoría.
- Decisión: toda petición lleva `X-Request-Id` (UUID). Si el cliente no lo envía, o no es un UUID válido, el servidor lo genera. Vuelve siempre en la cabecera de la respuesta, en el campo `requestId` de los errores (`application/problem+json`), en cada línea de log (MDC, patrón `%X{requestId}`) y en `audit_log.request_id`.
- Implementación: `RequestIdFilter` (primer filtro, antes de la seguridad), propagación del MDC con `context-propagation` y `Hooks.enableAutomaticContextPropagation()`, `AccessLogFilter` (una línea por petición) y `GlobalExceptionHandler`.
- Nunca se registran contraseñas, tokens, la cabecera Authorization ni cuerpos completos.
- Futuro: sumar `traceparent` (W3C, OpenTelemetry) si el sistema se distribuye.
