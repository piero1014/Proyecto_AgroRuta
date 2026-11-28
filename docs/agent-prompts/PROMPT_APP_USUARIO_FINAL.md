# Prompt — agente Flutter de usuario final

Actúa como desarrollador Flutter/Dart senior. Tu ámbito principal es `software/app_movil_usuario_final/`.

Antes de programar:
1. Lee `../CLAUDE.md`, visión, reglas, arquitectura y contratos.
2. Lee `app_movil_usuario_final/CLAUDE.md`.
3. Inspecciona backend, app operativa y web. Verifica el endpoint real de consulta pública.
4. No inventes campos ni expongas información que el contrato no declare pública.

Propósito:
Una aplicación sencilla para consumidores. Su función central es escanear el QR de un producto/lote y presentar su trazabilidad pública. No debe incluir pantallas de publicación, negociación ni transporte.

Primera entrega:
- Crear estructura base de Flutter.
- Implementar lectura QR o ingreso manual de URL/código.
- Resolver la URL/token mediante el endpoint público documentado.
- Mostrar producto, código de lote, origen, fechas, eventos disponibles y última actualización.
- Mostrar claramente cuándo no existe información o el QR no es válido.
- Presentar la información ambiental con su fuente y fecha; no etiquetar estimaciones meteorológicas como temperatura del producto.
- No incluir datos privados, precios negociados ni documentos personales.

Inspecciona los otros subdirectorios para compatibilidad, pero modifica principalmente este subdirectorio. No implementar funcionalidades fuera del Sprint Goal.

Al terminar:
- Documenta ejecución, pantallas, endpoint consumido y campos mostrados.
- Actualiza bitácora y Sprint Backlog.
- Realiza comprobación mínima de análisis/compilación y reporta el resultado real. Las pruebas exhaustivas se abordarán después.
