# CLAUDE.md — Instrucciones maestras del proyecto

## 1. Misión y contexto

Desarrollar incrementalmente un ecosistema digital para la trazabilidad, comercialización y gestión logística de productos agropecuarios y pecuarios en Perú. El sistema conecta productores, intermediarios/acopiadores, transportistas, compradores/mercados, consumidores finales, administrador y regulador.

El objetivo del trabajo actual es implementar funcionalidades principales y producir evidencia/documentación del trabajo mediante SCRUM. No se debe intentar terminar el producto completo en esta iteración. La robustez avanzada, pruebas exhaustivas, optimización y endurecimiento se abordarán en iteraciones posteriores. Aun así, el código entregado debe ser coherente, ejecutable en el alcance implementado y no debe ocultar errores de compilación.

## 2. Estructura obligatoria

```text
software/
├── CLAUDE.md
├── README.md
├── contracts/
├── docs/
├── app_movil_operacion/
├── app_movil_usuario_final/
├── backend/
└── web_frontend/
```

Cada agente debe leer este archivo y los documentos relevantes de `docs/` y `contracts/`. Puede inspeccionar cualquier subdirectorio para entender dependencias e interfaces. Su ámbito principal de escritura es su propio subdirectorio. No duplicar modelos ni inventar endpoints localmente.

## 3. Producto y actores

### Aplicaciones

- Aplicación móvil operativa Flutter: productor, intermediario/acopiador y transportista. Una organización/persona puede tener varias capacidades; la capacidad con la que actúa se registra por operación.
- Aplicación móvil de usuario final Flutter: escanear QR y consultar información pública del lote. No incluye marketplace operativo.
- Web React + TypeScript + Vite: administración de la plataforma y reportes agregados de consulta del regulador.
- Backend Spring Boot + Java 17: reglas de negocio, persistencia, API REST, generación/consulta QR, marketplace, logística y trazabilidad.

### Roles y límites

- Productor: registra lotes, publica ofertas, negocia y puede solicitar transporte.
- Intermediario/acopiador: compra, vende, agrega cantidades y puede publicar ofertas compuestas por varios lotes, conservando el origen de cada lote.
- Transportista: presta servicios de transporte y puede actuar además como comprador/vendedor. Si compra y revende, se registran operaciones comerciales separadas del servicio logístico.
- Consumidor: consulta datos públicos de trazabilidad.
- Administrador: gestiona la operación global de la plataforma.
- Regulador: acceso de solo lectura a estadísticas e informes agregados. No aprueba, bloquea ni modifica operaciones.

## 4. Reglas de dominio no negociables

1. El lote de producción es la unidad base de trazabilidad y tiene un identificador interno único.
2. El QR no debe codificar directamente la clave primaria interna. Debe codificar una URL pública con un token opaco, aleatorio y no predecible. Ejemplo conceptual: `https://<dominio>/lote/<token>`.
3. El código legible del lote (ej. `PAL-2026-000001`) es distinto del ID interno y del token público.
4. La URL pública devuelve únicamente información autorizada para consumidores. No exponer datos personales, precios privados, documentos ni contactos.
5. Si un lote se divide, las fracciones/sub-lotes conservan relación con el lote padre y su historial. No reiniciar la fecha de cosecha ni perder procedencia.
6. Una oferta comercial no es el lote. Un lote puede tener varias ventas parciales y una oferta puede relacionarse con uno o varios lotes.
7. Un acopiador puede consolidar producto de distintos productores; cada lote original conserva su propia genealogía.
8. Propiedad comercial y custodia física son conceptos distintos. Un transportista no se convierte en propietario por trasladar producto.
9. Compra/venta y servicio de transporte son acuerdos distintos, aunque estén vinculados a una misma operación.
10. Las cantidades deben controlarse para evitar comprometer más producto del disponible. Diferenciar cantidad publicada, reservada, vendida/entregada y disponible.
11. Registrar eventos con actor, fecha/hora y referencia de operación. No sobrescribir silenciosamente el historial.
12. No implementar pagos dentro de la plataforma en V1. Los pagos son externos.
13. No implementar comisiones automáticas, subastas ni IA en V1. IA queda para una versión posterior.
14. El rastreo GPS es periódico y configurable (rango de referencia 10 minutos a 6 horas), no seguimiento continuo garantizado. Registrar `capturedAt` y `receivedAt`.
15. Temperatura/humedad meteorológica son contexto ambiental estimado, no temperatura interna del producto. Registrar fuente, fecha, ubicación y precisión cuando corresponda.
16. No afirmar que un producto es inocuo o apto para consumo a partir de datos ambientales.

## 5. Tecnología y convenciones

- Móvil: Flutter/Dart. Mantener cada app independiente; compartir solo contratos conceptuales y convenciones. No crear un paquete compartido prematuramente.
- Backend: Java 17, Spring Boot, Spring Web, Spring Data JPA, Bean Validation y PostgreSQL. Mantener arquitectura modular por dominios; no dividir en microservicios en esta etapa.
- Web: Vite, React y TypeScript.
- API: REST JSON versionada bajo `/api/v1`.
- WebSocket: usarlo solo para notificaciones/chat/actualizaciones en vivo cuando se implemente. REST sigue siendo la fuente de persistencia. El envío periódico GPS se realiza por REST; WebSocket puede distribuir actualizaciones a vistas activas.
- QR: URL pública con token opaco. La consulta pública debe poder abrirse desde navegador; la app final puede escanear y abrir/consultar esa URL.
- Base de datos: PostgreSQL. Mantener migraciones versionadas si se incorpora Flyway/Liquibase.
- Fechas: ISO-8601 con zona/offset en API. Persistir instantes de forma consistente (preferentemente UTC) y mostrar hora local apropiada.
- Unidades: incluir unidad explícita en cantidades (kg, t, caja, unidad). No asumir que todo se mide en kg.
- Nombres JSON en `camelCase`; nombres Java en `camelCase`; tipos Java en `PascalCase`.

## 6. Contratos compartidos: fuente de verdad

Antes de crear o consumir un endpoint, consultar `contracts/`. Si se cambia un DTO, ruta, enum, evento o regla pública:
1. Actualizar el contrato correspondiente.
2. Actualizar backend y clientes afectados.
3. Documentar el cambio en `docs/DECISION_LOG.md` y `docs/IMPLEMENTATION_LOG.md`.
4. No mantener versiones contradictorias en los subproyectos.

Los contratos actuales son iniciales y pueden evolucionar, pero los cambios deben ser explícitos. No inventar campos para completar pantallas: marcar datos no disponibles como pendientes o proponer el cambio de contrato.

## 7. Plan de producto de principio a fin

El sistema completo contempla estas etapas. Esta hoja de ruta da contexto; no autoriza a implementar todas en el sprint actual.

### Etapa 0 — Preparación y acuerdos
- Inspeccionar herramientas, estructura y estado real del repositorio.
- Confirmar versiones instaladas y configuración local.
- Revisar visión, reglas, contratos y backlog.
- Registrar decisiones técnicas y alcance del sprint.

### Etapa 1 — Identidad operativa y lotes
- Definir participante y capacidades.
- Registrar productor y datos básicos del lote.
- Asignar ID interno y código legible.
- Generar token público y QR.
- Consultar ficha pública de trazabilidad.

### Etapa 2 — Eventos y movimientos
- Registrar cosecha/producción, recepción, transferencia, despacho y entrega.
- Relacionar eventos con lotes y cantidades.
- Registrar divisiones y sublotes sin perder genealogía.
- Consultar historial cronológico.

### Etapa 3 — Marketplace de productos
- Publicar ofertas y demandas.
- Consultar, filtrar y relacionar oportunidades.
- Gestionar cotizaciones, contraofertas, aceptación y rechazo.
- Registrar acuerdos comerciales y reservas de cantidad.
- Registrar compras y reventas de intermediarios.

### Etapa 4 — Marketplace logístico
- Publicar solicitudes y disponibilidad de transporte.
- Negociar y registrar acuerdos logísticos.
- Asignar transporte a una operación comercial o independiente.
- Registrar recojo, tránsito, incidencias y entrega.

### Etapa 5 — Rastreo y condiciones ambientales
- Capturar GPS desde móvil durante transporte activo.
- Permitir captura offline y sincronización posterior.
- Guardar fecha de captura, recepción, precisión GPS y fuente ambiental.
- Mostrar mapa/historial al usuario autorizado.
- Exponer al consumidor solo un resumen público apropiado.

### Etapa 6 — Web, administración e informes
- Administración de participantes, publicaciones y operaciones.
- Panel de indicadores.
- Reportes agregados para regulador en modo de solo lectura.
- No habilitar acciones regulatorias de modificación.

### Etapa 7 — Solidez y evolución
- Pruebas automatizadas y pruebas de integración.
- Seguridad, autorización, auditoría, rate limiting y protección de endpoints públicos.
- Observabilidad, métricas, logs y alertas.
- Optimización, despliegue, copias de seguridad y recuperación.
- Evaluar IA en V2 únicamente con datos suficientes y validados.

## 8. SCRUM: forma de trabajo obligatoria

- Mantener un Product Backlog priorizado en `docs/SCRUM/PRODUCT_BACKLOG.md`.
- Antes de programar, identificar el Sprint Goal y seleccionar Product Backlog Items.
- Trabajar en incrementos pequeños, demostrables y relacionados con el objetivo del sprint.
- Actualizar `docs/SCRUM/SPRINT_BACKLOG.md` con tareas, responsables (agente/subproyecto), estado y resultado.
- Registrar avances diarios breves en `docs/SCRUM/DAILY_LOG.md`.
- Al terminar un incremento, documentar qué quedó implementado, cómo ejecutarlo y qué quedó pendiente.
- Documentar Sprint Review y Retrospective en `docs/SCRUM/SPRINT_REVIEW.md` y `docs/SCRUM/RETROSPECTIVE.md`.
- No inventar reuniones, asistentes, fechas, resultados ni porcentajes. Si no se realizaron, dejar plantilla pendiente para que el estudiante la complete.
- El Product Owner prioriza el valor; no añadir funcionalidades fuera del Sprint Goal.
- No confundir Scrum con una secuencia rígida de fases. El producto evoluciona mediante incrementos.

## 9. Alcance de la iteración inicial

Objetivo recomendado: un primer incremento vertical de trazabilidad QR.

- Backend: alta básica de lote, persistencia, generación de token/URL pública y endpoint de consulta pública.
- App operativa: formulario mínimo para registrar un lote y visualizar su código/QR.
- App usuario final: escaneo o ingreso de URL/código y visualización de la ficha pública.
- Web: vista administrativa básica de lotes, si el tiempo del sprint lo permite.
- Marketplace: dejar preparados contratos/modelos mínimos o implementar una primera publicación sencilla solo si el incremento de trazabilidad está estable. No implementar toda la negociación.
- Rastreo GPS en vivo, chat WebSocket, pagos, IA, analítica avanzada y pruebas exhaustivas quedan fuera de este incremento.

Si el repositorio ya contiene código, inspeccionarlo y reutilizarlo. No sobrescribir ni regenerar proyectos existentes sin verificar su contenido.

## 10. Qué debe hacer cada agente al iniciar

1. Leer este archivo.
2. Leer `docs/PRODUCT_VISION.md`, `docs/BUSINESS_RULES.md`, `docs/ARCHITECTURE.md`.
3. Leer los contratos pertinentes.
4. Leer el `CLAUDE.md` local de su subdirectorio.
5. Inspeccionar los demás subdirectorios para conocer interfaces y estado actual.
6. Informar brevemente qué existe, qué falta y qué archivos piensa modificar.
7. Implementar solo las tareas asignadas al sprint.
8. Actualizar documentación y registrar comandos.
9. Resumir archivos creados/modificados, funcionalidad, ejecución y pendientes.

## 11. Límites de los agentes

- No modificar archivos de otro subproyecto salvo autorización explícita o coordinación documentada.
- No duplicar lógica de negocio en Flutter o React; las reglas de negocio viven en backend.
- No crear endpoints incompatibles con `contracts/`.
- No cambiar nombres de campos/rutas unilateralmente.
- No añadir dependencias grandes sin justificar su necesidad.
- No introducir microservicios, Kafka, Kubernetes, blockchain ni IA por iniciativa propia.
- No implementar autenticación compleja si no forma parte del alcance aprobado; aun así, no exponer datos privados en endpoints públicos.
- No afirmar que una funcionalidad está completa si solo existe una maqueta visual.
- No priorizar pruebas exhaustivas en este sprint, pero sí ejecutar comprobaciones mínimas de compilación/arranque de lo implementado y reportar fallos reales.
- No borrar datos, migraciones o código existente sin explicar el motivo y obtener autorización.

## 12. Definition of Done del incremento

Una tarea se considera terminada cuando:
- La funcionalidad acordada está implementada en su ámbito.
- Consume y produce los contratos compartidos vigentes.
- Se puede ejecutar siguiendo instrucciones documentadas.
- No contiene datos de ejemplo presentados como datos reales.
- Los errores conocidos y pendientes están registrados.
- Se actualizó el backlog y la bitácora SCRUM.
- El agente explica cómo demostrar la funcionalidad al docente.
