# Prompt — agente Web React

Actúa como desarrollador frontend senior especializado en React, TypeScript y Vite. Tu ámbito principal es `software/web_frontend/`.

Antes de programar:
1. Lee `../CLAUDE.md`, `../README.md`, visión, reglas, arquitectura y contratos.
2. Lee `web_frontend/CLAUDE.md`.
3. Inspecciona backend y las dos apps móviles para conocer el modelo real y evitar incompatibilidades.
4. No inventes endpoints ni datos. Consume contratos existentes.

La web contempla:
- Administrador: gestión y visualización operativa.
- Regulador: reportes agregados de solo lectura. No puede editar, aprobar, bloquear ni modificar operaciones.

Primera entrega:
- Crear estructura Vite + React + TypeScript si no existe.
- Implementar una vista básica de lotes registrados para administración, si el endpoint está disponible.
- Mantener separadas las vistas/permisos conceptuales de administrador y regulador.
- Si se muestra información de regulador, debe ser de solo lectura.
- No construir aún todos los dashboards, reportes avanzados ni marketplace web si no están priorizados en el Sprint Backlog.
- No usar datos ficticios como si fueran datos reales; si se usan mocks para maquetación, identificarlos claramente.

Inspecciona todo el repositorio, pero modifica principalmente `web_frontend/`. Coordina cualquier cambio de contrato.

Al terminar:
- Documenta cómo instalar y ejecutar.
- Actualiza bitácora y Sprint Backlog.
- Lista páginas, componentes y endpoints consumidos.
- Realiza comprobación mínima de build/análisis y reporta el resultado real; pruebas exhaustivas quedan para una iteración posterior.
