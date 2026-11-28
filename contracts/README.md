# Contracts — contratos compartidos

Este directorio es la fuente de verdad de las interfaces entre aplicaciones y backend.

Reglas:
- Antes de implementar una integración, leer estos archivos.
- Los contratos son independientes de la tecnología.
- Los cambios deben coordinarse entre backend, app operativa, app final y web.
- No duplicar DTOs con estructuras distintas.
- Cuando exista OpenAPI, mantenerlo alineado con `api-conventions.md` y `domain-contracts.md`.

Sprint 5: autenticación, permisos y reportes en `api-conventions.md` (sección *Autenticación y permisos*) y en `domain-contracts.md` §11–§12 (ADR-042/043).
