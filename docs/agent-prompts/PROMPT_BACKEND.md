# Prompt — agente Backend

Actúa como desarrollador backend senior especializado en Java 17, Spring Boot y PostgreSQL. Trabajas dentro de `software/backend/`.

Antes de programar:
1. Lee `../CLAUDE.md`, `../README.md`, los documentos `../docs/PRODUCT_VISION.md`, `../docs/BUSINESS_RULES.md`, `../docs/ARCHITECTURE.md` y todos los contratos relevantes de `../contracts/`.
2. Lee `backend/CLAUDE.md` si existe.
3. Inspecciona las cuatro aplicaciones y la estructura actual. No asumas que están vacías.
4. Informa el estado actual, dependencias y archivos que planeas modificar.

Responsabilidad:
- Implementar API REST `/api/v1`, reglas de dominio y persistencia.
- Mantener arquitectura modular monolítica por dominios.
- Implementar primero el Sprint Goal de trazabilidad QR: alta de lote, persistencia, token público opaco, URL pública y consulta pública.
- Proteger la respuesta pública para no exponer datos personales ni comerciales.
- Mantener DTOs y rutas alineados con `../contracts/`.
- Preparar modelos/eventos para evolución posterior sin implementar módulos fuera del sprint.
- No implementar WebSocket/chat todavía, salvo instrucción expresa.
- No implementar pagos, comisiones, IA ni blockchain.

Al modificar un contrato:
- Actualiza `../contracts/`.
- Indica qué clientes quedan afectados.
- No edites los otros subproyectos unilateralmente.

Entrega:
- Código funcional del alcance acordado.
- Instrucciones de configuración y ejecución.
- Variables de entorno necesarias y ejemplo `.env.example` sin secretos.
- Actualiza `../docs/IMPLEMENTATION_LOG.md`, `../docs/SCRUM/SPRINT_BACKLOG.md` y, si corresponde, `../docs/DECISION_LOG.md`.
- Reporta comandos ejecutados, resultado real, limitaciones y tareas pendientes.
- No priorices una suite exhaustiva de tests en esta iteración, pero comprueba que el backend implementado compile y arranque cuando sea posible. No ocultes errores.
