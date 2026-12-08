# ADR 0002: contrato OpenAPI primero y espacio activo por cabecera

- Estado: aceptada
- Decisión: el contrato vive en `src/main/resources/static/openapi.yaml` y Swagger UI lo muestra desde el primer día. Los controladores lo implementan por fases. El front genera sus clientes desde ese archivo.
- Espacio activo: los endpoints de negocio exigen la cabecera `X-Workspace-Id`, validada contra las membresías del usuario. El token identifica al usuario; la cabecera, el espacio.
- Dinero: números decimales en JSON, `BigDecimal` en el servidor, `NUMERIC(14,2)` en base de datos.
- Errores: `application/problem+json` (RFC 7807).
