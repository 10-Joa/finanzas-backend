# ADR 0001: monolito modular con arquitectura hexagonal por módulo

- Estado: aceptada
- Contexto: se busca mantenibilidad y poder extraer módulos en el futuro sin rehacer.
- Decisión: un solo despliegue dividido en módulos (`identity`, `ledger`, `recurring`, `installments`, `projects`, `savings`, `reports`, `imports`). Cada módulo sigue puertos y adaptadores: `api`, `domain`, `application` (`port.in`, `port.out`, `service`), `adapter` (`in.web`, `out.persistence`).
- Reglas (verificadas con ArchUnit en `ArchitectureTest`): el dominio no usa Spring ni Reactor; la aplicación no conoce adaptadores; un módulo solo usa el `api` de otro; `ledger` no depende de los demás.
- Consecuencias: más archivos al inicio, a cambio de dominio probable sin infraestructura y límites claros entre módulos.
