# Sprint Backlog

## Sprint 1 — Incremento de trazabilidad QR

**Sprint Goal:** registrar un lote desde la app operativa, generar una URL/QR público y permitir que el usuario final consulte la ficha pública.

| Tarea | Subproyecto responsable | PBI | Estado |
|---|---|---|---|
| Definir DTO y endpoint de alta de lote | backend | PBI-01 | Implementado y probado en H2 (`POST /api/v1/lots`, contrato §2.1). Falta verificar con PostgreSQL real |
| Crear persistencia básica de lotes | backend | PBI-01 | Implementado (JPA + migración Flyway V1). Probado en H2; arranque con PostgreSQL pendiente |
| Generar token público y URL QR | backend | PBI-02 | Implementado (token de 256 bits, `publicTraceabilityUrl`, `GET /lote/{token}`). Rotación pendiente |
| Implementar endpoint de consulta pública | backend | PBI-03 | Implementado (`GET /api/v1/public/traceability/{token}`). En Sprint 2 se amplió con eventos y genealogía |
| Crear formulario de registro de lote | app_movil_operacion | PBI-01 | Hecho (2026-11-09); validación del contrato §2.1 + prueba de integración contra el backend real |
| Mostrar código/QR del lote registrado | app_movil_operacion | PBI-02 | Hecho (2026-11-09); QR de `publicTraceabilityUrl` (qr_flutter) |
| Implementar lectura/ingreso de QR | app_movil_usuario_final | PBI-03 | Hecho (2026-11-09); cámara (mobile_scanner) e ingreso manual; verificado en el Samsung A22 escaneando el QR del lote registrado desde la app operativa |
| Mostrar ficha pública de trazabilidad | app_movil_usuario_final | PBI-03 | Hecho (2026-11-09); prueba de integración contra el backend real |
| Crear vista web básica de lotes (si el tiempo lo permite) | web_frontend | PBI-04 | Hecho (2026-11-09); lista, detalle, QR, genealogía e historial; verificado en Chrome contra el backend real |
| Actualizar documentación y preparar demo | equipo | Todos | Pendiente |

Tareas adicionales del backend descubiertas en el sprint:

| Tarea | Subproyecto responsable | PBI | Estado |
|---|---|---|---|
| Listado paginado de lotes para la web (`GET /api/v1/lots`) | backend | PBI-04 | Implementado y probado en H2 |
| Arrancar el backend con PostgreSQL real (`spring-boot:run`) | backend | PBI-01 | Hecho el 2026-11-07, en la sesión del Sprint 2: V1 aplicada en PostgreSQL 17.4 (puerto 8081, porque 8080 lo usa Docker Desktop) |

El equipo debe ajustar tareas al tiempo real disponible. No marcar tareas como terminadas sin haber implementado y verificado el resultado.

## Sprint 2 — Historial de trazabilidad y genealogía de lotes

**Sprint Goal:** permitir registrar eventos y movimientos asociados a un lote, consultar su historial cronológico y conservar su trazabilidad cuando se divide en sublotes.

Numeración: el pedido del sprint usaba PBI-05..10, pero PBI-07..10 del Product Backlog son del marketplace. Correspondencia: eventos = PBI-05, división = PBI-06, historial = PBI-20, movimientos = PBI-21, genealogía = PBI-22, ficha pública = PBI-23.

| Tarea | Subproyecto responsable | PBI | Estado |
|---|---|---|---|
| Migración V2: `lot_events`, `available_quantity`, `root_lot_id` | backend | PBI-05/06 | Hecho; aplicada en PostgreSQL 17.4 y en H2 |
| Registrar eventos con tipos extensibles (`POST /lots/{id}/events`) | backend | PBI-05 | Hecho; verificado en PostgreSQL |
| Historial cronológico, con ancestros opcionales (`GET /lots/{id}/events`) | backend | PBI-20 | Hecho; verificado en PostgreSQL |
| Movimientos origen → destino (`POST/GET /lots/{id}/movements`) | backend | PBI-21 | Hecho; verificado en PostgreSQL |
| División en sublotes con control de disponible y bloqueo | backend | PBI-06 | Hecho; verificado en PostgreSQL, incluida la concurrencia |
| Genealogía: original, padre, ancestros, hijos, árbol y eventos (`GET /lots/{id}/genealogy`) | backend | PBI-22 | Hecho; verificado en PostgreSQL |
| Ficha pública QR con eventos públicos y genealogía | backend | PBI-23 | Hecho; verificado que no expone datos privados |
| Actualizar contratos y documentación | backend | Todos | Hecho |
| Registrar eventos, movimientos y divisiones desde la app operativa | app_movil_operacion | PBI-05/06/21 | Pendiente (la app existe; faltan estas pantallas) |
| Mostrar historial y genealogía en la app del usuario final | app_movil_usuario_final | PBI-23 | Hecho (2026-11-09): eventos públicos y procedencia del sublote (campos `events` y `genealogy` de §3) |

Criterios de aceptación 1–9 del Sprint 2: verificados a nivel API (backend) el 2026-11-07 con `backend/scripts/demo_sprint2.py` contra PostgreSQL. Falta demostrarlos desde las aplicaciones cliente.

## Sprint 3 — Marketplace agropecuario

**Sprint Goal:** conectar productores, intermediarios y transportistas mediante publicaciones, cotizaciones, contraofertas y acuerdos comerciales, en un marketplace de productos y otro de servicios de transporte. Solo publicación y negociación; la ejecución logística y el GPS corresponden al Sprint 4.

| Tarea | Subproyecto responsable | PBI | Estado |
|---|---|---|---|
| Migración V3 (participantes, publicaciones, negociaciones, acuerdos, `committed_quantity`) | backend | Todos | Hecho; aplicada en PostgreSQL 17.4 y en H2 |
| Registro y consulta de participantes con capacidades | backend | PBI-24 | Hecho; verificado en PostgreSQL |
| Publicar oferta de producto con lotes asociados | backend | PBI-07 | Hecho; verificado en PostgreSQL |
| Publicar demanda de compra | backend | PBI-08 | Hecho; verificado en PostgreSQL |
| Consultar y filtrar publicaciones (producto, tipo, ubicación, estado) | backend | PBI-07/08 | Hecho; verificado en PostgreSQL |
| Cotización, contraoferta, aceptación, rechazo, cancelación, vencimiento e historial | backend | PBI-09 | Hecho; verificado en PostgreSQL (el vencimiento solo en H2) |
| Acuerdo comercial con reserva transaccional por lote y cancelación que libera | backend | PBI-10 | Hecho; verificado en PostgreSQL, incluida la concurrencia (la cancelación concurrente no se probó) |
| Publicar oferta de transporte | backend | PBI-11 | Hecho; verificado en PostgreSQL |
| Solicitar transporte | backend | PBI-12 | Hecho; verificado en PostgreSQL |
| Negociar y registrar el acuerdo logístico | backend | PBI-25 | Hecho; verificado en PostgreSQL |
| Actualizar contratos y documentación | backend | Todos | Hecho |
| Pantallas de marketplace, negociación y transporte en la app operativa | app_movil_operacion | PBI-07..12, 24, 25 | Transporte hecho (Sprint 4); marketplace y negociación pendientes |
| Vista administrativa de publicaciones y acuerdos | web_frontend | — | Pendiente (la web existe con lotes, transportes, participantes y regulador; faltan publicaciones y acuerdos) |

Criterios de demostración 1–13: verificados a nivel API el 2026-11-07 con `backend/scripts/demo_sprint3.py` contra PostgreSQL. **El Sprint no está terminado de punta a punta:** faltan las integraciones en las aplicaciones cliente.

## Sprint 4 — Gestión logística y seguimiento

**Sprint Goal:** ejecutar los acuerdos de transporte, hacer seguimiento GPS periódico, registrar observaciones ambientales y confirmar la entrega. La oferta y solicitud de transporte y su vínculo con acuerdos comerciales se adelantaron en el Sprint 3.

| Tarea | Subproyecto responsable | PBI | Estado |
|---|---|---|---|
| Migración V4 (operaciones, carga, entregas, GPS, observaciones) | backend | Todos | Hecho; aplicada en PostgreSQL 17.4 y en H2 |
| Ciclo de vida de la operación (asignar, preparar, iniciar, llegar, finalizar, cancelar) | backend | PBI-26 | Hecho; verificado en PostgreSQL |
| Carga por lote con genealogía y exclusión entre operaciones | backend | PBI-26 | Hecho; verificado en PostgreSQL, incluida la concurrencia |
| Registrar ubicaciones GPS (lotes offline, desordenados, idempotentes) | backend | PBI-13 | Hecho; verificado en PostgreSQL |
| Consultar la última ubicación, el historial y un intervalo | backend | PBI-14 | Hecho (API); verificado en PostgreSQL |
| Observaciones ambientales con fuente y ámbito | backend | PBI-27 | Hecho; verificado en PostgreSQL |
| Confirmación de entrega y eventos de hitos | backend | PBI-28 | Hecho; verificado en PostgreSQL |
| Actualizar contratos y documentación | backend | Todos | Hecho |
| Proyecto Flutter Android, configuración centralizada de la URL, cliente REST y errores por código | app_movil_operacion | PBI-26 | Hecho (2026-11-07) |
| Lista y detalle de transportes; crear operación, asignar, preparar, iniciar, llegar, finalizar, cancelar | app_movil_operacion | PBI-26 | Hecho; verificado contra el backend real (prueba de integración) y en un Samsung A22 (Android 13) |
| Captura GPS periódica (intervalo del backend) con servicio en primer plano | app_movil_operacion | PBI-13 | Hecho; verificado en el teléfono con GPS real, app en segundo plano y pantalla apagada |
| Cola offline SQLite, sincronización por lotes, duplicados por `clientPointId` | app_movil_operacion | PBI-13 | Hecho; verificado en el teléfono con modo avión y en la prueba de integración |
| Última ubicación e historial con filtro temporal | app_movil_operacion | PBI-14 | Hecho (lista; sin mapa) |
| Observaciones ambientales con fuente y ámbito | app_movil_operacion | PBI-27 | Hecho; verificado en el teléfono y en la prueba de integración |
| Confirmación de entrega (parcial, rechazos de cantidad y de receptor) | app_movil_operacion | PBI-28 | Hecho; verificado el 2026-11-09 en la prueba de integración (rechazos y PARTIAL) y en el teléfono (PARTIAL con observación obligatoria → COMPLETED) |
| Mostrar el recorrido al usuario autorizado (mapa) | web_frontend / app_movil_operacion | PBI-14 | Parcial (2026-11-09): la web muestra el recorrido como trazado SVG ordenado por captura, con distancia y tramos sin captura; la app, como lista. Falta un mapa georreferenciado |

Criterios de demostración 1–11: verificados a nivel API el 2026-11-07 con `backend/scripts/demo_sprint4.py` contra PostgreSQL. **El Sprint no está terminado de punta a punta:** la captura GPS real desde el móvil y la visualización del recorrido dependen de las apps cliente, que aún no existen.

Actualización 2026-11-09 (app_movil_operacion): el flujo de la app operativa (transporte → inicio → GPS real → sin conexión → sincronización → llegada → entrega → finalización) se verificó contra el backend real en PostgreSQL 17.4, con la prueba `test/integration` y en un Samsung A22 (Android 13). Detalle en `docs/IMPLEMENTATION_LOG.md`. Siguen pendientes: el mapa del recorrido y la web, la cola persistente de observaciones y la protección frente al cierre del proceso por la optimización de batería.

Los sprints 2–4 son una planificación tentativa, no compromisos de fechas.

## Sprint 5 — Autenticación, permisos, reportes y administración web

**Sprint Goal:** que cada operación se ejecute con una identidad autenticada y con permisos aplicados por el servidor, y que el regulador consulte reportes agregados con gráficas.

| Tarea | Subproyecto | PBI | Estado |
|---|---|---|---|
| Proponer y documentar el cambio de contrato (ADR-042/043) | todos | PBI-29, PBI-15 | Hecho |
| Cuentas, login JWT, administrador inicial y gestión de cuentas | backend | PBI-29 | Hecho; `SecurityFlowTest` y PostgreSQL |
| Matriz de permisos por rol, vínculo de identidad y lecturas privadas | backend | PBI-29 | Hecho; verificado en pruebas, demos 2–4 y teléfono |
| Reglas: GPS solo del transportista, lote con capacidad requerida, entrega por el receptor autenticado | backend | PBI-29, PBI-13, PBI-28 | Hecho |
| Reporte agregado `GET /reports/summary` | backend | PBI-15 | Hecho; sin datos personales (verificado) |
| Login, áreas por rol, reportes con gráficas, marketplace, participantes y cuentas | web_frontend | PBI-15, PBI-29, PBI-30 | Hecho; 20 pruebas + 4 de integración; capturas en Chrome |
| Login, sesión persistente, cierre por 401 y entrega por el receptor | app_movil_operacion | PBI-29 | Hecho; 27 pruebas + 2 de integración; Android 13 |
| Scripts y pruebas de integración con autenticación | backend / apps / web | — | Hecho |
| Renovación de token, cambio de contraseña, límite de intentos | backend | PBI-18 | Pendiente |
| Marketplace y negociación en la app operativa | app_movil_operacion | PBI-07..12, 25 | Pendiente |

Sprint Review y Retrospective: plantillas pendientes de completar por el equipo (no se inventan).

## Sprint 6 — Marketplace móvil: identidad visual, registro por rol y negociación

**Sprint Goal:** que un productor, un acopiador y un transportista se registren desde la app y lleven una oportunidad hasta un acuerdo comercial y un acuerdo logístico, en una interfaz de marketplace con la identidad de AgroRuta.

| Tarea | Subproyecto | PBI | Estado |
|---|---|---|---|
| Diagnóstico del estado actual y decisiones del PO (registro abierto, login con correo, alcance de las fases 2 y 3) | todos | — | Hecho |
| Contrato: auto-registro y perfil privado (ADR-044, §13) | contracts | PBI-31 | Hecho |
| `POST /auth/register`, `GET`/`PUT /profile` y migración V6 | backend | PBI-31 | Hecho; 16/16 pruebas |
| Tema, paleta, logo, splash, ícono y componentes reutilizables | app_movil_operacion | PBI-32 | Hecho |
| Login con correo, registro por rol y perfil (ver y editar) | app_movil_operacion | PBI-31 | Hecho; integración real OK |
| Navegación Mercado/Mapa/Actividad/Perfil adaptada al rol | app_movil_operacion | PBI-32 | Hecho (Mapa: estado vacío, sin mapa) |
| Productor: publicar producto en pasos, mis productos, necesidades, negociar, solicitar transporte | app_movil_operacion | PBI-07, PBI-09, PBI-12 | Hecho; integración real OK |
| Acopiador: publicar necesidad, buscar productos, negociar, comprar, solicitar transporte | app_movil_operacion | PBI-08, PBI-09, PBI-10, PBI-12 | Hecho; integración real OK |
| Transportista: cargas con precio sugerido, ofertar, acuerdo logístico → Mis viajes | app_movil_operacion | PBI-25 | Hecho; integración real OK |
| Recorrido de la UI en un teléfono Android | app_movil_operacion | — | **Pendiente** (no había dispositivo conectado) |
| Mapa (flutter_map + OSM) con coordenadas en los resúmenes | backend + app | PBI-33 | Pendiente (próximo incremento) |
| WebSocket STOMP para negociaciones, mercado y actividad | backend + app | PBI-16 | Pendiente |

Sprint Review y Retrospective: plantillas pendientes de completar por el equipo (no se inventan).

## Sprint 7 — Mapa del mercado y tiempo real

**Sprint Goal:** que los usuarios vean las oportunidades en un mapa real y reciban las nuevas oportunidades, propuestas y cambios de estado sin recargar, con REST como fuente de verdad.

| Tarea | Subproyecto | PBI | Estado |
|---|---|---|---|
| Contrato de eventos, temas y seguridad (realtime-events.md, ADR-046) | contracts | PBI-16 | Hecho |
| STOMP `/ws` con JWT, destinos de usuario, temas del mercado y publicación después de persistir | backend | PBI-16 | Hecho; `RealtimeAndMapFlowTest` |
| Coordenadas en los resúmenes, `showOnMap` (V7) y `GET /map/participants` (ADR-047) | backend | PBI-33 | Hecho |
| RealtimeService (reconexión, resincronización, sin duplicados) y pantallas en vivo | app_movil_operacion | PBI-16 | Hecho; integración real y teléfono |
| Mapa flutter_map + OSM: categorías, filtros por rol, tarjeta, búsqueda local, mi ubicación | app_movil_operacion | PBI-33 | Hecho; verificado en el teléfono |
| Coordenadas en los formularios y consentimiento en el perfil | app_movil_operacion | PBI-33 | Hecho |
| Tracking GPS en vivo en el mapa | backend + app | PBI-14 | Pendiente |
| Proveedor de teselas para producción, relay STOMP para varias instancias | backend + app | PBI-18 | Pendiente |

Sprint Review y Retrospective: plantillas pendientes de completar por el equipo (no se inventan).


## Sprint 8 — Plataforma web de administración, monitoreo y trazabilidad

**Sprint Goal:** que el administrador vea de un vistazo el estado de AgroRuta y que el fiscalizador pueda reconstruir el origen, el recorrido y el destino de un lote a partir de registros reales.

| Tarea | Subproyecto | PBI | Estado |
|---|---|---|---|
| Contratos §15–§16, matriz de permisos y tema de supervisión (ADR-048, ADR-049) | contracts | PBI-36, PBI-37 | Hecho |
| Panel, publicaciones con antigüedad, directorio, historial, búsqueda y trazabilidad de lote, mapa | backend | PBI-36, PBI-14 | Hecho; `OversightFlowTest` |
| Exportación CSV con los mismos filtros y auditoría | backend | PBI-37 | Hecho |
| Datos antiguos con vista previa, confirmación y categorías protegidas (V8) | backend | PBI-38 | Hecho |
| Aviso WebSocket de supervisión y conexión del fiscalizador | backend | PBI-16 | Hecho; `RealtimeAndMapFlowTest` |
| Barra lateral por rol, dashboard con gráficos, listados con filtros y exportación | web_frontend | PBI-36, PBI-37 | Hecho; capturas con datos reales |
| Trazabilidad de lote: cadena, línea temporal, movimientos y mapa Leaflet | web_frontend | PBI-36, PBI-14 | Hecho; verificado con LOT-2026-000140 |
| Gestión de datos antiguos y auditoría en la web | web_frontend | PBI-38 | Hecho (pruebas); sin datos antiguos reales para eliminar |
| Regiones normalizadas, proveedor de teselas y transacción conjunta de la auditoría | backend + web | PBI-18 | Pendiente |

Sprint Review y Retrospective: plantillas pendientes de completar por el equipo (no se inventan).


## Sprint 9 — Trazabilidad pública mediante QR

**Sprint Goal:** que cualquier consumidor escanee el QR y vea, sin cuenta, el producto, el lote, el origen, los tiempos, una condición estimada honesta, el recorrido y la historia, solo con datos reales.

| Tarea | Subproyecto | PBI | Estado |
|---|---|---|---|
| Contrato §3.1 y ADR-050 (coordenadas reducidas, condición estimada, tiempo en mercado) | contracts | PBI-39 | Hecho |
| Datos derivados con 4 consultas fijas, caché con verificación del token y títulos para el consumidor | backend | PBI-39 | Hecho; `PublicTraceabilityQrFlowTest` |
| Página `/traceability/{token}` para móvil con mapa del recorrido | web_frontend | PBI-39, PBI-23 | Hecho; captura real |
| Rate limiting en el proxy inverso | despliegue | PBI-18 | Pendiente (documentado) |

Sprint Review y Retrospective: plantillas pendientes de completar por el equipo (no se inventan).
