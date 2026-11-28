# Proyecto de software: trazabilidad y marketplace agropecuario

Este repositorio organiza cuatro aplicaciones que comparten un backend y contratos comunes:

- `app_movil_operacion/`: Flutter para productores, intermediarios/acopiadores y transportistas.
- `app_movil_usuario_final/`: Flutter para consumidores que consultan trazabilidad mediante QR.
- `backend/`: Java 17 + Spring Boot + PostgreSQL.
- `web_frontend/`: Vite + React + TypeScript para administración y consulta de reportes del regulador.
- `contracts/`: contratos compartidos y fuente de verdad de las interfaces.
- `docs/`: visión, reglas, arquitectura y documentación SCRUM.

## Principio de trabajo

Antes de programar, leer `CLAUDE.md`, `docs/` y `contracts/`. Los cuatro agentes pueden inspeccionar todo el repositorio, pero cada uno debe modificar principalmente su propio subdirectorio. Los cambios en contratos compartidos deben coordinarse y reflejarse en todos los consumidores.

## Primera entrega sugerida

Construir una primera funcionalidad vertical y demostrable:

1. Registrar un lote desde la aplicación operativa.
2. Persistir el lote en el backend.
3. Generar una referencia pública segura y un QR.
4. Consultar la trazabilidad pública del lote desde la aplicación del usuario final.
5. Mostrar en la web una vista administrativa básica de los lotes registrados.

El marketplace (ofertas, demandas y negociación) se implementa por incrementos posteriores, siguiendo el Product Backlog. No intentar construir todo el sistema en un solo sprint.

## Comandos iniciales

Los comandos concretos dependen de las herramientas instaladas. Cada agente debe revisar el proyecto antes de instalar dependencias o generar archivos y documentar los comandos ejecutados en `docs/IMPLEMENTATION_LOG.md`.
