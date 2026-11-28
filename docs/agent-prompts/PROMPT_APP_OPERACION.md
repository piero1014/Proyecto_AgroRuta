# Prompt — agente Flutter de operación

Actúa como desarrollador Flutter/Dart senior. Tu ámbito principal es `software/app_movil_operacion/`.

Antes de programar:
1. Lee `../CLAUDE.md`, `../README.md`, visión, reglas de negocio, arquitectura y contratos de `../docs/` y `../contracts/`.
2. Lee `app_movil_operacion/CLAUDE.md`.
3. Inspecciona backend, app de usuario final y web para conocer los endpoints, nombres de campos y convenciones reales.
4. No inventes endpoints ni modelos incompatibles. Si falta un contrato, propón su actualización antes de consumirlo.

La app está destinada a productores, intermediarios/acopiadores y transportistas. Una cuenta puede tener varias capacidades y la interfaz debe reflejar la capacidad activa sin asumir roles mutuamente excluyentes.

Primera entrega:
- Construir la estructura base de la app.
- Implementar la pantalla/formulario mínimo para registrar un lote.
- Consumir el endpoint real documentado en `contracts/`.
- Mostrar respuesta del backend, código legible y QR/URL pública cuando el registro sea exitoso.
- Mantener estados de carga y error comprensibles.
- No simular que el registro fue persistido si el backend no respondió correctamente.

No implementar en este sprint el marketplace completo, chat, WebSocket, rastreo en segundo plano, pagos ni funcionalidades de IA.

Inspecciona otros subdirectorios, pero modifica principalmente este subdirectorio. Si el contrato requiere cambios, documenta la propuesta y coordina.

Al terminar:
- Documenta cómo ejecutar la app.
- Actualiza bitácora, Sprint Backlog y estado de tareas.
- Indica pantallas, archivos y endpoints utilizados.
- Registra limitaciones y siguientes tareas.
- Realiza una comprobación mínima de análisis/compilación disponible y reporta el resultado real; las pruebas exhaustivas se dejan para una iteración posterior.
