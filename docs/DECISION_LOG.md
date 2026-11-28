# Registro de decisiones

| ID | Decisión | Estado | Motivo |
|---|---|---|---|
| ADR-001 | Lote como unidad base de trazabilidad | Aprobada | Mantener historia desde origen |
| ADR-002 | QR contiene URL pública con token opaco, no ID interno | Aprobada | Separar identificador interno y acceso público |
| ADR-003 | Lote dividido conserva vínculo con lote padre | Aprobada | No perder genealogía |
| ADR-004 | Marketplace de productos y marketplace logístico separados pero relacionados | Aprobada | Diferenciar compraventa y servicio |
| ADR-005 | Transportista puede tener capacidad dual | Aprobada | Puede transportar y comerciar en operaciones distintas |
| ADR-006 | Negociación mediante cotizaciones y contraofertas | Aprobada | Flexibilidad comercial |
| ADR-007 | REST para persistencia; WebSocket para eventos en vivo | Propuesta aprobada | Evitar usar socket como base de datos |
| ADR-008 | Backend modular monolítico inicialmente | Propuesta aprobada | Reducir complejidad inicial |
| ADR-009 | Sin pagos, comisiones automáticas ni IA en V1 | Aprobada | Controlar alcance |

Agregar nuevas decisiones con fecha, contexto, alternativas y consecuencias.

### ADR-010 — Token público opaco en tabla separada (2026-11-07, backend, Sprint 1)
- **Contexto:** el QR debe codificar una URL con un token no predecible, revocable, distinto del UUID interno y del código legible.
- **Decisión:** tabla `public_lot_tokens` (token, lote, estado `ACTIVE`/`REVOKED`, fechas). Token = 32 bytes `SecureRandom` en Base64 URL-safe sin relleno (43 caracteres). Un token desconocido, revocado o mal formado devuelve el mismo 404.
- **Alternativas:** columna `public_token` en `product_lots` (más simple, pero complica la rotación y el historial); UUID v4 como token (menos entropía, se parece al ID interno).
- **Consecuencias:** se pueden rotar tokens sin tocar el lote. El endpoint de rotación queda pendiente.

### ADR-011 — URL del QR configurable y redirección `/lote/{token}` en el backend (2026-11-07, backend, Sprint 1)
- **Contexto:** la URL `https://<dominio>/lote/<token>` debe poder abrirse desde un navegador, y aún no existe una página pública en `web_frontend`.
- **Decisión:** base configurable con `PUBLIC_TRACEABILITY_BASE_URL` (por defecto `http://localhost:8080/lote`); el backend responde `GET /lote/{token}` con un 302 hacia `/api/v1/public/traceability/{token}`.
- **Consecuencias:** al abrir la URL en un navegador se ve el JSON. Cuando la web tenga su propia página `/lote/:token`, basta con cambiar la variable. Los QR ya emitidos llevan la base vigente en el momento de emitirse, así que conviene fijar el dominio definitivo antes de producción.

### ADR-012 — Imagen QR generada en el cliente (2026-11-07, backend, Sprint 1)
- **Decisión:** el backend devuelve `publicTraceabilityUrl`; la app operativa dibuja el QR.
- **Motivo:** evita añadir una librería de imágenes (ZXing) al backend y un endpoint binario en este sprint.
- **Consecuencias:** si se necesita imprimir el QR desde la web, se puede agregar después un endpoint PNG/SVG, coordinándolo en el contrato.

### ADR-013 — Formato del código legible `LOT-AAAA-NNNNNN` (2026-11-07, backend, Sprint 1)
- **Decisión:** prefijo configurable (`LOT`), año de registro en `America/Lima` y secuencia global de BD (`lot_code_seq`) con 6 dígitos.
- **Alternativas:** prefijo por producto (`PAL-...`), que requiere un catálogo de productos aún inexistente; secuencia por año, que requiere una tabla de contadores con bloqueo.
- **Consecuencias:** es único y seguro ante concurrencia; los números no se reinician cada año.

### ADR-014 — Flyway para el esquema y H2 solo en pruebas (2026-11-07, backend, Sprint 1)
- **Decisión:** las migraciones versionadas están en `db/migration` y Hibernate funciona en modo `ddl-auto=validate`. H2 (modo PostgreSQL) solo en scope `test`, para verificar sin depender de credenciales locales.
- **Consecuencias:** el SQL de las migraciones debe ser compatible con PostgreSQL y con H2, o habrá que separar ubicaciones por proveedor en el futuro. H2 no reemplaza una verificación contra PostgreSQL real.

### ADR-015 — Concreción del contrato de alta de lote (2026-11-07, backend, Sprint 1)
- **Contrato anterior:** `domain-contracts.md` definía `ProductLot` sin especificar el cuerpo del alta, los valores de `unit` ni cómo entregar la URL del QR.
- **Cambio (aditivo):** se agregan `CreateLotRequest`, el enum `unit` (`KG`, `T`, `BOX`, `UNIT`), `publicTraceabilityUrl` en `LotResponse`, `LotSummaryResponse`, `PageResponse` y los códigos de error (ver `contracts/domain-contracts.md` §2.1 y `contracts/api-conventions.md`).
- **Componentes afectados:** `app_movil_operacion` (alta y QR), `app_movil_usuario_final` (extraer el token de la URL), `web_frontend` (listado). No hay implementaciones previas que se rompan.
- **Pendiente de acuerdo con el equipo:** catálogo de `productType`/`variety` y ampliación del enum `unit`.

### ADR-016 — Eventos en tabla única de solo inserción y tipos extensibles (2026-11-07, backend, Sprint 2)
- **Decisión:** tabla `lot_events`. `event_type` es VARCHAR sin CHECK y el enum Java indica cómo se registra cada tipo (USER, MOVEMENT, SYSTEM o RESERVED). No existe un endpoint para editar o borrar eventos: las correcciones se registran como `CORRECTION_RECORDED` con referencia al evento corregido (`related_event_id`).
- **Alternativas:** una tabla por tipo de evento (rígida); un CHECK en la BD (cada tipo nuevo exigiría una migración).
- **Consecuencias:** agregar un tipo solo requiere cambiar el código y el contrato. La validación de tipos vive en el backend.

### ADR-017 — Movimiento como evento `MOVED` con origen y destino (2026-11-07, backend, Sprint 2)
- **Decisión:** un movimiento físico es un evento `MOVED` con columnas `from_*`/`to_*` en `lot_events`, registrado mediante `POST /lots/{id}/movements`.
- **Motivo:** mantiene una única línea de tiempo y evita duplicar fechas y actor en otra tabla. Separa custodia y ubicación de propiedad: `TRANSFERRED` queda reservado para el marketplace.
- **Consecuencias:** cuando exista `TransportOperation` (Sprint 4), `related_operation_id` podrá vincular el movimiento con la operación logística.

### ADR-018 — Cantidad disponible y bloqueo pesimista en la división (2026-11-07, backend, Sprint 2)
- **Decisión:** `product_lots.quantity` es inmutable (cantidad de origen); `available_quantity` se reduce al dividir. La división bloquea al padre con `SELECT ... FOR UPDATE` (`PESSIMISTIC_WRITE`), y el CHECK `0 <= available_quantity <= quantity` actúa como última barrera.
- **Alternativas:** bloqueo optimista con `@Version` (exige reintentos en el cliente); calcular el disponible como `quantity - SUM(hijos)` (es costoso y no protege ante concurrencia sin bloqueo).
- **Consecuencias:** verificado con dos divisiones simultáneas en PostgreSQL: una responde 201 y la otra 409. Cuando el marketplace reserve o venda cantidades (PBI-10), deberá usar el mismo `available_quantity` y el mismo bloqueo, o separar los conceptos publicado, reservado y vendido.

### ADR-019 — Genealogía con `parent_lot_id` + `root_lot_id` (2026-11-07, backend, Sprint 2)
- **Decisión:** cada lote guarda su padre directo y su lote original. La genealogía completa se carga con una sola consulta por `root_lot_id` y el árbol se arma en memoria. El UUID del lote se asigna en la aplicación (`Persistable`) para que un lote original sea su propia raíz en el mismo INSERT.
- **Alternativas:** CTE recursiva (`WITH RECURSIVE`) sobre `parent_lot_id`; tabla de cierre (closure table).
- **Consecuencias:** soporta divisiones sucesivas de cualquier profundidad. La consolidación de varios lotes en uno (varios padres) no cabe en este modelo y requerirá una tabla de relaciones cuando se implemente `CONSOLIDATED`.

### ADR-020 — Historial heredado del sublote hasta la división (2026-11-07, backend, Sprint 2)
- **Decisión:** el historial de un sublote (con ancestros) incluye los eventos de cada ancestro con `occurredAt` ≤ instante de la división que separó esa rama. Los eventos posteriores del padre no se heredan. La división usa la hora del servidor (no es retroactiva) para que el corte sea consistente.
- **Consecuencias:** un sublote no muestra lo que ocurrió después con el remanente del padre o con sus hermanos. Ante un empate de instante, el evento del ancestro se ordena primero.

### ADR-021 — Exposición pública de eventos y genealogía (2026-11-07, backend, Sprint 2)
- **Decisión:** la ficha pública muestra solo eventos con `publicVisible = true` (por defecto true, configurable por evento). De cada evento se exponen tipo, fecha, descripciones de ubicación, descripción y código de lote. De la genealogía solo se exponen códigos legibles (linaje) y el número de sublotes.
- **No se expone:** UUID, tokens de otros lotes, coordenadas, actor, cantidad disponible, `source` ni ids relacionados.
- **Riesgo conocido:** la `description` la escribe el usuario. Si contiene datos privados, se publicará salvo que el evento se marque `publicVisible = false`. Las apps deben advertirlo en el formulario.

### ADR-022 — Participantes con tipo principal y capacidades acumulables (2026-11-07, backend, Sprint 3)
- **Decisión:** `participantType` (`PRODUCER`/`INTERMEDIARY`/`CARRIER`) define capacidades por defecto, y se pueden agregar más (p. ej. un transportista con `BUYER`). Cada publicación, negociación y acuerdo guarda la capacidad con la que actúa cada parte (`actingCapability`), validada contra las capacidades del participante y las permitidas para esa operación.
- **Identificadores:** se usan valores en inglés (`PRODUCER`, `INTERMEDIARY`, `CARRIER`) por consistencia con el resto de enums del contrato (`KG`, `HARVESTED`, `ACTIVE`). Equivalen a PRODUCTOR, INTERMEDIARIO y TRANSPORTISTA del pedido del sprint.
- **Consecuencias:** sin autenticación, el cliente declara su `participantId`. Cuando exista autenticación, se derivará del token sin cambiar el modelo.

### ADR-023 — Una tabla de publicaciones por mercado; contrato con rutas separadas (2026-11-07, backend, Sprint 3)
- **Decisión:** `product_listings` (ofertas y demandas, con `listing_type`) y `transport_listings` (ofertas y solicitudes de transporte). Se mantienen las rutas del contrato (`/offers`, `/purchase-requests`) y se agregan `/product-listings` (búsqueda combinada, cierre y negociación) y `/transport-*`.
- **Alternativas:** cuatro tablas (duplica columnas y consultas); una sola tabla para ambos mercados (mezcla compraventa con servicio, en contra de la regla 9).
- **Consecuencias:** los filtros por tipo, producto, ubicación y estado son una sola consulta por mercado.

### ADR-024 — Motor de negociación común con propuestas inmutables y turnos (2026-11-07, backend, Sprint 3)
- **Decisión:** `negotiations` + `negotiation_proposals`, usados por ambos mercados (`market`). Las propuestas son de solo inserción y numeradas. Solo responde la parte que no hizo la última propuesta. Los estados terminales no admiten cambios. `@Version` en la negociación evita que dos acciones simultáneas se apliquen ambas (`409 CONCURRENT_MODIFICATION`).
- **Vencimiento:** perezoso, sin tareas programadas. La siguiente acción persiste `EXPIRED` (transacción con `noRollbackFor`) y la consulta muestra `effectiveStatus`.
- **Consecuencias:** la aceptación crea un acuerdo **comercial** o **logístico** según el mercado. Son tablas distintas.

### ADR-025 — Reserva transaccional de cantidades compartida con la división (2026-11-07, backend, Sprint 3)
- **Decisión:** al aceptar se bloquean publicación → lotes (en orden de UUID), se valida y se compromete en una transacción. El lote suma `committed_quantity` y descuenta `available_quantity`, que es **el mismo campo** que usa la división del Sprint 2 bajo el mismo bloqueo. Los CHECK de la BD son la última barrera (`available + committed ≤ quantity`; `committed ≤ quantity` en publicación y líneas).
- **Publicar no reserva:** se valida que cada línea quepa en el disponible actual del lote, pero solo la aceptación compromete. Así, varias ofertas sobre el mismo lote no bloquean la división ni otras ventas hasta que haya un acuerdo.
- **Cancelar un acuerdo:** libera la cantidad en orden inverso (regla 10) y registra un evento privado.
- **Verificado en PostgreSQL:** dos aceptaciones simultáneas de 600 kg sobre 1000 kg dieron [200, 409]. Aceptar 1000 kg en paralelo con dividir el mismo lote dio solo una operación exitosa.
- **Pendiente:** varias ofertas sobre el mismo lote pueden publicar en conjunto más que su disponible ("publicado" no se controla entre ofertas). El compromiso real sí está protegido.

### ADR-026 — Historial comercial del lote como evento privado (2026-11-07, backend, Sprint 3)
- **Decisión:** `SALE_AGREED`/`SALE_AGREEMENT_CANCELLED` se registran en `lot_events` con `relatedOperationId` = acuerdo y `publicVisible = false`. La ficha pública no los muestra. El detalle comercial (precio, partes) solo está en `commercial_agreements`.
- **Consecuencias:** se diferencia la operación comercial del movimiento físico (`MOVED`) y no se modifica ningún evento existente. La transferencia de propiedad (`TRANSFERRED`) sigue reservada para cuando se registre la entrega.

### ADR-027 — Transporte: oferta sin descuento de capacidad; solicitud atendida una vez (2026-11-07, backend, Sprint 3)
- **Decisión:** la oferta de transporte es disponibilidad temporal y puede originar varios acuerdos (solo se valida que la carga no supere la capacidad). La solicitud pasa a `FULLY_COMMITTED` con el primer acuerdo y vuelve a `ACTIVE` si este se cancela. El acuerdo logístico puede referenciar un acuerdo comercial.
- **Consecuencias:** la agenda o calendario del vehículo y la ejecución del servicio quedan para el Sprint 4.

### ADR-028 — Ciclo de vida de la operación con ARRIVED y COMPLETED (2026-11-07, backend, Sprint 4)
- **Decisión:** `PENDING → ASSIGNED → READY → IN_TRANSIT → ARRIVED → DELIVERED → COMPLETED`, más `CANCELLED` (solo antes de iniciar). Respecto a los estados sugeridos se agregan `ARRIVED` y `COMPLETED`, porque los criterios distinguen llegada (7), confirmación de entrega (8) y finalización (9). Hay una sola operación no cancelada por acuerdo logístico. `@Version` protege las transiciones simultáneas.
- **Consecuencias:** las incidencias en ruta y la cancelación de un transporte iniciado quedan para un sprint posterior. Tampoco se cancela un acuerdo logístico con el transporte iniciado.

### ADR-029 — Hitos del transporte como eventos de trazabilidad; GPS fuera de los eventos (2026-11-07, backend, Sprint 4)
- **Decisión:** solo los hitos físicos generan eventos por lote: `DISPATCHED` (inicio), `MOVED` (llegada, origen → destino) y `DELIVERED`/`DELIVERY_REJECTED` (entrega). Todos llevan `relatedOperationId` = operación. Los puntos GPS se guardan en `tracking_points` y no generan eventos, no modifican lotes y no se publican.
- **Alternativas:** un evento `IN_TRANSIT` por punto (inflaría el historial y lo haría público).
- **Consecuencias:** el historial público muestra el despacho, el traslado y la entrega, sin placa, conductor, coordenadas ni sensores. No se genera `TRANSFERRED`: la entrega no transfiere propiedad.

### ADR-030 — GPS por lotes idempotentes y validación por elemento (2026-11-07, backend, Sprint 4)
- **Decisión:** un único `POST` admite de 1 a 500 puntos en cualquier orden. Cada punto se valida por separado (`BatchResult`: aceptados, duplicados, rechazados con índice y campo). Hay idempotencia con `clientPointId` (UNIQUE por operación). La ventana válida es [`startedAt`, `arrivedAt`]. Se aceptan puntos sincronizados tarde aunque la operación ya esté entregada o finalizada. La "última ubicación" se calcula por `capturedAt`, no por llegada.
- **Contrato:** `ambientTemperatureC`, `ambientHumidityPercent` y `environmentalSource` salen de `TrackingPoint` hacia `EnvironmentalObservation`. No había consumidores. `speed` se define en m/s.
- **Consecuencias:** un reenvío simultáneo del mismo lote puede chocar con la restricción única y responder `409 DATA_INTEGRITY_CONFLICT`. El cliente reintenta y recibe esos puntos como duplicados.

### ADR-031 — Observaciones ambientales con fuente y ámbito explícitos (2026-11-07, backend, Sprint 4)
- **Decisión:** módulo independiente. Cada observación indica `sourceType` (`PHYSICAL_SENSOR` | `MANUAL_READING` | `WEATHER_ESTIMATE`) y `scope` (`OUTDOOR_AMBIENT` | `CARGO_COMPARTMENT`). No existe una fuente "teléfono" ni un ámbito "interior del producto". Una estimación meteorológica solo describe el ambiente exterior. La respuesta incluye `measured` e `interpretation`.
- **Consecuencias:** se cumplen las reglas 15 y 16 de CLAUDE.md. Si en el futuro se integra un proveedor meteorológico, sus datos entrarán como `WEATHER_ESTIMATE`. Hoy no hay ninguna integración externa.

### ADR-032 — Carga del transporte: base comercial o física y exclusión entre operaciones (2026-11-07, backend, Sprint 4)
- **Decisión:** si el acuerdo logístico está vinculado a un acuerdo comercial, la carga se precarga y se limita a sus asignaciones por lote. Si no, se limita a la cantidad física del lote (`available + committed`). En ambos casos se descuenta lo asignado a otras operaciones en curso, con bloqueo de lotes en orden de UUID.
- **Verificado en PostgreSQL:** dos preparaciones simultáneas de 600 kg sobre un lote de 1000 kg dieron [200, 409].
- **Consecuencias:** el transporte no toca `availableQuantity` ni `committedQuantity`: custodia y propiedad siguen separadas (regla 8).

### ADR-033 — Entrega con estado de recepción coherente (2026-11-07, backend, Sprint 4)
- **Decisión:** hay una entrega por operación. El receptor es el contratante o el comprador vinculado. Lo entregado nunca supera lo transportado (validación más CHECK en la BD). `receptionStatus` debe ser coherente con las cantidades, y las observaciones son obligatorias salvo en `ACCEPTED`. Lo no recibido genera `DELIVERY_REJECTED` privado.
- **Consecuencias:** las devoluciones, los reclamos y el cierre comercial (o la transferencia de propiedad) quedan para un sprint posterior.

### ADR-034 — App operativa: Flutter Android sin paquetes de estado ni inyección (2026-11-07, app_movil_operacion, Sprint 4)
- **Decisión:** proyecto Flutter nuevo (la carpeta solo tenía `CLAUDE.md`; no había código de sprints anteriores), solo plataforma Android. Estado con `StatefulWidget` + `ChangeNotifier`/`ListenableBuilder`; dependencias en un contenedor propio (`AppServices`). Dependencias agregadas: `http`, `geolocator`, `sqflite`, `connectivity_plus`, `path`; en desarrollo `sqflite_common_ffi` (pruebas con el mismo SQLite).
- **Consecuencias:** sin `provider`/`riverpod`/`get_it`. La lógica de negocio sigue en el backend: la app replica validaciones solo para avisar antes de enviar y siempre muestra el rechazo del backend.

### ADR-035 — Estados y acciones tomados del backend, incluido DELIVERED (2026-11-07, app_movil_operacion, Sprint 4)
- **Contexto:** el pedido del Sprint 4 para la app listaba `PENDING, ASSIGNED, READY, IN_TRANSIT, ARRIVED, COMPLETED, CANCELLED`, pero el contrato (§6.1, ADR-028) y el backend tienen además `DELIVERED` entre `ARRIVED` y `COMPLETED`.
- **Decisión:** la app usa exactamente los 8 estados del backend (no inventa ni omite estados). Los botones se habilitan con `allowedActions` de la respuesta y con el rol del participante activo (transportista / contratante / receptor). No es una inconsistencia del contrato; no se modificó.

### ADR-036 — Captura GPS con servicio en primer plano de geolocator y frecuencia del backend (2026-11-07, app_movil_operacion, Sprint 4)
- **Decisión:** `Geolocator.getPositionStream` con `AndroidSettings(intervalDuration = trackingIntervalMinutes, foregroundNotificationConfig)` → servicio Android en primer plano `foregroundServiceType=location` con notificación persistente y wake lock. Se inicia con la app visible al pulsar *Iniciar*, por eso basta el permiso "mientras se usa la app" (no se pide `ACCESS_BACKGROUND_LOCATION`). Se añade una lectura inmediata al iniciar y el botón *Capturar ahora*. La sesión activa se persiste en SQLite y se reanuda al reabrir la app.
- **`source`:** siempre `DEVICE_GPS`. En Android 12+ geolocator usa el proveedor *fused* y no expone si la lectura vino de GNSS o de red; la precisión real se envía en `gpsAccuracyMeters`. No se usa `DEVICE_NETWORK`.
- **Lecturas repetidas:** verificado en un Samsung A22 (Android 13): el sistema entregó la misma lectura (mismo instante) a dos solicitudes seguidas y se crearon dos puntos con distinto `clientPointId`. Corrección: la app no genera un punto si ya existe uno de la misma operación con el mismo `capturedAt`.
- **Lectura previa al inicio (2026-11-09):** al suscribirse, el proveedor entrega primero la última posición conocida, y en el teléfono se atribuyó al viaje nuevo una lectura del viaje anterior (el backend la rechazó). Corrección: la app recibe el `startedAt` del backend, lo guarda y descarta las lecturas anteriores. Aplica la misma regla que el backend, con la hora del servidor.
- **Consecuencias / límites:** si el usuario fuerza el cierre, Android detiene el servicio hasta reabrir la app; no hay arranque tras reiniciar el teléfono. En Android 13+ no se solicita `POST_NOTIFICATIONS`, así que la notificación puede no verse (la captura sigue).

### ADR-037 — Cola GPS persistente: nada se borra y solo un 200 marca sincronizado (2026-11-07, app_movil_operacion, Sprint 4)
- **Decisión:** tabla SQLite `tracking_points` con estado `PENDING`/`SYNCED`/`REJECTED`, `attempts` y `last_error`. Envío en lotes de ≤ 500 por `POST .../tracking-points`. Con `200 BatchResult`: los índices de `rejected[]` → `REJECTED` (no se reintentan); el resto (aceptados o duplicados) → `SYNCED`. Con error de red, 5xx u otro error de API → siguen `PENDING` y se reintenta con el mismo `clientPointId` (idempotente); `409 DATA_INTEGRITY_CONFLICT` se reintenta una vez de inmediato (ADR-030). Disparadores: cada captura, recuperación de conectividad (`connectivity_plus`), cada 60 s si hay pendientes y a pedido.
- **Llegada:** antes de `arrive` se detiene la captura y se intenta sincronizar; lo que quede pendiente se envía después (el backend acepta puntos del viaje sincronizados tarde).
- **Observaciones ambientales:** sin cola persistente en este sprint; si falla la red el formulario conserva la observación y el reintento reutiliza su `clientObservationId`.

### ADR-038 — URL del backend centralizada y configurable en tiempo de ejecución (2026-11-07, app_movil_operacion, Sprint 4)
- **Decisión:** `lib/core/config/app_config.dart` es el único lugar con la URL. Prioridad: valor guardado en *Configuración* > `--dart-define=API_BASE_URL` > `http://localhost:8081`. Teléfono por USB: `adb reverse tcp:8081 tcp:8081`; emulador: `http://10.0.2.2:8081`; Wi-Fi: IP LAN. HTTP en claro solo en el manifiesto de debug.

### ADR-039 — Web de solo lectura; agregados del regulador en el navegador y propuesta de endpoint de reportes (2026-11-09, web_frontend)
- **Decisión:** la web (Vite + React + TS) solo usa `GET` documentados. El administrador ve lotes, transportes (con recorrido GPS) y participantes. El regulador ve **solo agregados**, sin botones, formularios ni enlaces a registros. La ficha pública `/lote/:token` es el destino natural del QR (`PUBLIC_TRACEABILITY_BASE_URL=http://<web>/lote`). Las únicas dependencias son `react`, `react-dom` y `qrcode`; el enrutador es propio.
- **Incompatibilidad documentada (no se modificó el contrato):**
  - *Contrato actual:* no existe un endpoint de reportes; solo están los listados paginados `GET /lots` y `GET /transport-operations` (size ≤ 100).
  - *Problema:* para mostrar agregados, el navegador del regulador descarga registros individuales (nombres públicos de productor, placas, conductor) aunque la vista no los muestre. Además, cuesta O(n) peticiones.
  - *Cambio propuesto:* `GET /api/v1/reports/summary?from=&to=` → `{ lots: { original, subLots, byProductType: [{ productType, unit, count, quantity }], byMonth: [...] }, transports: { byStatus: {...}, completed }, deliveries: { byReceptionStatus: {...} } }`. Calculado en el servidor, sin identificadores ni nombres.
  - *Componentes afectados:* backend (endpoint nuevo) y web (sustituir `buildRegulatorReport` por la llamada). Las apps no se ven afectadas.
  - *Compatibilidad:* es aditivo; ningún cliente existente cambia.
- **Consecuencias:** sin autenticación, la separación administrador/regulador es solo de vistas. El recorrido se dibuja en SVG sin mapa base: no hay servicios externos ni claves.

### ADR-040 — App de usuario final: un solo endpoint público, escaneo con mobile_scanner (2026-11-09, app_movil_usuario_final)
- **Decisión:** proyecto Flutter nuevo (Android, `site.clikplus.agroruta_consulta`), con `http` y `mobile_scanner` (QR por cámara). También admite ingreso manual de la URL o el token. El token se extrae del último segmento de la URL (§2.1), así que funciona con cualquier dominio del QR (web o backend). Solo se consume `GET /api/v1/public/traceability/{token}`, y los campos desconocidos se ignoran.
- **Información ambiental:** la ficha pública (§3) no incluye observaciones ni recorrido. La app no inventa esos datos: muestra que no se publican en esta versión y aclara que una estimación meteorológica no es la temperatura del producto.
- **Consecuencias:** la URL del backend se fija con `--dart-define=API_BASE_URL`; el cambio desde la app solo dura hasta cerrarla (sin almacenamiento local, para no añadir dependencias).

### ADR-041 — App operativa: registro de lote y QR (primera entrega del prompt) (2026-11-09, app_movil_operacion)
- **Decisión:** módulo `features/lots` con `LotApi` (`POST/GET /lots`). El formulario replica las reglas de §2.1 solo para avisar antes de enviar; los errores del backend se muestran por campo y en un diálogo. El resultado se muestra únicamente tras el `201`: código legible y QR de `publicTraceabilityUrl` (`qr_flutter`). El contrato no asocia el lote a un participante, así que el nombre público del productor se precarga con el participante activo si tiene la capacidad `PRODUCER`.
- **Consecuencias:** eventos, movimientos, divisiones y marketplace siguen pendientes en la app.

### ADR-042 — Autenticación, roles y vínculo de identidad (2026-11-09, backend + clientes; Sprint 5)
- **Contrato actual:** sin autenticación. Cada operación declara `participantId` (y sus variantes `sellerParticipantId`, `buyerParticipantId`, `requesterParticipantId`, `carrierParticipantId`, `receiverParticipantId`) y el backend solo valida que el participante exista, esté activo y tenga la capacidad. El regulador y el administrador se distinguen solo en la web.
- **Problema detectado:** cualquiera puede actuar en nombre de otro participante, leer negociaciones y acuerdos ajenos (precios privados) o enviar GPS a un transporte ajeno. La regla "el regulador es de solo lectura" no se aplica en el servidor.
- **Cambio propuesto:**
  1. **Cuentas de usuario** (`user_accounts`): rol `ADMIN`, `REGULATOR` u `OPERATOR`. Un `OPERATOR` representa exactamente un participante; las cuentas `ADMIN` y `REGULATOR` no representan participantes. Contraseñas con BCrypt.
  2. **Endpoints de autenticación:** `POST /api/v1/auth/login` devuelve un JWT HS256 firmado con `JWT_SECRET` (variable de entorno; nunca en el código); `GET /api/v1/auth/me`. Los clientes envían `Authorization: Bearer`.
  3. **Gestión de usuarios** (`ADMIN`): `POST/GET /api/v1/users` y `POST /api/v1/users/{id}/status`. El primer administrador se crea al arrancar con `BOOTSTRAP_ADMIN_USERNAME`/`BOOTSTRAP_ADMIN_PASSWORD`.
  4. **Matriz de permisos (servidor):**
     - público: login, `/public/**` y `/lote/**`;
     - `REGULATOR`: solo `/reports/**`;
     - `ADMIN`: lectura de todo, más participantes, usuarios y reportes; no ejecuta operaciones comerciales ni logísticas;
     - `OPERATOR`: lectura y operaciones. Todo campo de identidad del cuerpo debe ser **su propio participante** (`403 IDENTITY_MISMATCH`), y los listados privados (negociaciones, acuerdos y transportes) exigen `participantId` = el propio (`403 PARTICIPANT_SCOPE_REQUIRED`).
  5. **Reglas de negocio que dependen de la identidad:**
     - solo el transportista de la operación envía GPS y observaciones (`403 NOT_TRANSPORT_CARRIER`);
     - registrar un lote exige la capacidad `PRODUCER`, `INTERMEDIARY` o `COLLECTOR`, y el lote guarda `registeredByParticipantId` (campo aditivo);
     - la entrega solo la confirma el receptor autenticado (ya era la regla de §6.4; ahora se verifica la identidad).
- **Componentes afectados:**
  - backend;
  - app operativa: login, token, el receptor confirma la entrega con su propia cuenta;
  - web: login y área según el rol del token;
  - scripts de demostración, semilla y pruebas de integración: inician sesión;
  - la app de usuario final **no** cambia (solo usa el endpoint público).
- **Compatibilidad:** es un **cambio incompatible** para los clientes operativos, que deben enviar el token. Para no romper las pruebas existentes del backend, `agroruta.security.enabled` (por defecto `true`) se desactiva únicamente en la configuración de pruebas de los Sprints 1–4. Las pruebas nuevas lo activan. Los DTO existentes no cambian (solo se agrega `registeredByParticipantId`).

### ADR-043 — Reportes agregados en el servidor (2026-11-09, backend + web; Sprint 5; reemplaza la propuesta de ADR-039)
- **Cambio:** `GET /api/v1/reports/summary?from=&to=` (roles `REGULATOR` y `ADMIN`). Devuelve solo conteos y sumas por unidad:
  - lotes;
  - transportes por estado;
  - entregas por estado de recepción y cantidades;
  - negociaciones y acuerdos por estado;
  - puntos GPS;
  - series mensuales.

  No incluye nombres, identificadores, precios, placas, coordenadas ni datos de contacto. El intervalo se aplica sobre la fecha de registro de cada entidad.
- **Componentes afectados:** backend (nuevo módulo `reporting`) y web (el regulador deja de descargar listados). Es aditivo.

- **Verificación de ADR-042/043 (2026-11-09):**
  - implementados como se propusieron;
  - SecurityFlowTest, demos de los Sprints 2–4 sobre PostgreSQL, integración de las tres apps y la web, y flujo en Android 13 con tres cuentas;
  - ADR-039 queda reemplazado: la web ya no agrega en el navegador.

### ADR-044 — Auto-registro desde la app y perfil privado del participante (2026-11-25, backend + app_movil_operacion; Sprint 6)
- **Contrato actual:** solo el administrador crea participantes y cuentas (ADR-042). `participants` no guarda contactos ni documentos (§8).
- **Problema detectado:** el producto requiere que productores, transportistas y acopiadores se registren desde la app, cada uno con datos de su rol, y que puedan editarlos.
- **Decisión del Product Owner (2026-11-25):** registro abierto (la cuenta queda activa) e ingreso con correo o usuario.
- **Cambio:**
  1. `POST /api/v1/auth/register` (público) crea, en una sola transacción:
     - el participante, con tipo según el rol: `PRODUCER`→`PRODUCER`, `CARRIER`→`CARRIER`, `COLLECTOR`→`INTERMEDIARY`;
     - su perfil privado;
     - una cuenta `OPERATOR` con `username` = correo en minúsculas.
     Responde como el login.
  2. `GET`/`PUT /api/v1/profile`: perfil propio del operador. No existe lectura del perfil de otro participante.
  3. Migración V6:
     - tabla `participant_profiles` (documento, teléfono, correo único, ubicación con coordenadas opcionales, zona, tipo de negocio, productos, vehículo, información comercial);
     - `user_accounts.username` pasa a VARCHAR(120).
  4. Reglas por rol validadas en el servidor y repetidas en la app:
     - productor: zona y productos;
     - transportista: zona, vehículo y capacidad;
     - acopiador: tipo de negocio y productos.
     Códigos nuevos: `409 EMAIL_TAKEN`, `403 PROFILE_REQUIRES_OPERATOR`.
- **Privacidad:** el perfil no se agrega a `ParticipantResponse`, ni a búsquedas, reportes o la ficha pública. Hay una prueba que verifica que `GET /participants/{id}` no contiene teléfono ni documento.
- **Qué no se implementa:**
  - reputación: el campo `reputation` existe y siempre es `null`, y la app muestra "Sin calificaciones";
  - fotos, por falta de almacenamiento de archivos;
  - vehículos como entidad;
  - límite de intentos, verificación de correo y captcha en el registro abierto, que quedan en PBI-18.
- **Componentes afectados:**
  - backend;
  - app operativa: registro, login con correo y perfil;
  - web: sin cambios; las cuentas auto-registradas aparecen en *Usuarios* como `OPERATOR` y se pueden deshabilitar.
- **Compatibilidad:** es aditivo. El login sigue igual (solo amplía el largo máximo) y los DTO existentes no cambian.
- **Verificación:**
  - `RegistrationProfileFlowTest` (16/16 pruebas del backend OK);
  - prueba de integración de la app `backend_marketplace_test.dart` contra PostgreSQL, que registra tres roles, cubre la negociación y el transporte, y comprueba en `psql` los perfiles y las negociaciones aceptadas.

### ADR-045 — UI de marketplace en la app operativa: tema central, navegación por rol, sin paquetes de estado (2026-11-25, app_movil_operacion; Sprint 6)
- **Decisiones:**
  - **Tema:** un solo tema (`core/theme`: `AppColors`, `AppTheme`, `AppTextStyles`, `AppButtonStyles`, `AppCardStyles`) con la paleta del logo oficial. El logo está en `assets/branding/agroruta_logo.png`, sin modificar, y se usa en el splash, el login, el registro y el ícono Android (generado con `flutter_launcher_icons`, dependencia solo de desarrollo).
  - **Navegación:** inferior, con Mercado (inicio) · Mapa · Actividad · Perfil. El contenido depende del rol (`Session.role`: el del registro o el inferido del tipo de participante):
    - productor: necesidades de compra;
    - acopiador: productos en venta;
    - transportista: cargas que necesitan transporte.
    No se usa un saludo como panel principal.
  - **Estado:** se mantiene ADR-034, sin paquetes de estado ni de inyección. `MarketApi` concentra las llamadas REST y los widgets no llaman HTTP directamente.
  - **Estados del backend:** se usan tal cual (`ACTIVE`/`FULLY_COMMITTED`/`CLOSED`, `PENDING`/`COUNTEROFFERED`/…), con etiquetas en español. No se crean estados BORRADOR ni VENDIDO.
  - **Cambios sin recargar:** hasta implementar WebSocket (PBI-16), la negociación abierta se consulta cada 15 s y el contador de Actividad cada 30 s, por REST. Esto es provisional y está documentado: la persistencia y la fuente de verdad siguen siendo REST.
  - **Mapa:** la pestaña existe sin mapa (estado vacío honesto). Se implementará con `flutter_map` + OpenStreetMap en el próximo incremento. Las publicaciones ya pueden guardar coordenadas.
- **Pendiente de contrato para el mapa:** `ProductListingSummary` y `TransportListingSummary` no exponen `latitude`/`longitude`. Habrá que agregarlos (cambio aditivo) antes de dibujar marcadores.

### ADR-046 — Notificaciones en tiempo real con STOMP sobre WebSocket (2026-11-25, backend + app_movil_operacion; Sprint 7)
- **Contrato actual:** `contracts/realtime-events.md` solo definía el sobre y una lista de candidatos. La app consultaba por REST cada 15–30 s (ADR-045).
- **Problema:** las negociaciones, las nuevas oportunidades y los cambios de transporte deben verse sin recargar a mano.
- **Decisión:**
  - **Pila:** Spring WebSocket + STOMP con broker simple en memoria (`spring-boot-starter-websocket`, única dependencia nueva del backend). Sin Kafka, Redis ni RabbitMQ: una sola instancia no lo necesita. Si se escala a varias instancias, habría que cambiar a un relay STOMP (RabbitMQ), y se documentaría como cambio aparte.
  - **Regla:** REST persiste y WebSocket avisa. Los controladores publican después de que el servicio transaccional retornó (transacción confirmada). Un fallo al notificar se registra y no afecta la operación.
  - **Seguridad:**
    - CONNECT con el mismo JWT; cuenta activa con rol OPERATOR o ADMIN;
    - SUBSCRIBE solo a `/user/queue/events` y `/topic/market/**`;
    - SEND prohibido.
    - Las negociaciones y el transporte van solo a las cuentas de las partes (destinos de usuario). No hay temas por negociación que un tercero pueda escuchar.
  - **Nombres:** se mantiene la convención del contrato (`dominio.accion`). La tabla de equivalencias con los nombres del pedido está en el contrato.
  - **App:** `stomp_dart_client` (puro Dart). Hay un único `RealtimeService`:
    - una conexión por sesión y rol;
    - estados conectado, reconectando y desconectado;
    - reconexión cada 5 s y evento local `client.resync` para recargar por REST;
    - eventos sin duplicados por `eventId`.

    Las pantallas se suscriben con `RealtimeListener`; los widgets no manejan sockets. La consulta periódica queda solo como respaldo cuando no hay conexión.
- **Componentes afectados:**
  - backend (`realtime/`, controladores de publicaciones, negociaciones y transporte; `SecurityConfig` permite el handshake `/ws`);
  - app operativa;
  - la web no cambia.
- **Compatibilidad:** es aditivo; los endpoints REST no cambian.
- **Verificación:**
  - `RealtimeAndMapFlowTest` con servidor real y cliente STOMP: CONNECT sin token o con token inválido rechazado, eventos a las partes, nada a un tercero, tema del mercado y suscripción prohibida que cierra la sesión;
  - integración de la app `backend_realtime_test.dart`;
  - Samsung A22: el indicador "En vivo", la necesidad publicada por otra cuenta aparece sola en el mapa y la contraoferta aparece sola en la negociación abierta.

### ADR-047 — Mapa del mercado con flutter_map + OpenStreetMap y consentimiento para aparecer (2026-11-25, backend + app_movil_operacion; Sprint 7)
- **Problema:** el mapa necesita coordenadas de las publicaciones (no estaban en los resúmenes, ADR-045) y ubicar a transportistas y acopiadores, cuya ubicación es un dato privado del perfil (ADR-044).
- **Decisión:**
  1. **Coordenadas en las búsquedas:** `latitude`/`longitude` (aditivos) en `ProductListingSummary` y `TransportListingSummary`; ya eran visibles en el detalle.
  2. **Consentimiento:** `showOnMap` en el perfil, por defecto `false` (migración V7). `GET /map/participants` devuelve solo a quienes lo activaron, con ubicación redondeada a unos 110 m, nombre, rol, zona, productos o vehículo y publicaciones activas. Nunca devuelve contactos.
  3. **App:**
     - `flutter_map` 8 + `latlong2`, con teselas de OpenStreetMap (`tile.openstreetmap.org`), `userAgentPackageName` propio y atribución visible;
     - categorías con filtro (Productos, Necesidades, Cargas, Transportistas, Acopiadores, Productores) y valores por defecto según la pregunta de cada rol;
     - tarjeta inferior con la acción principal;
     - búsqueda local por descripción, sin servicio de geocodificación;
     - "Mi ubicación";
     - nuevas publicaciones en vivo (ADR-046).
     - Los formularios de necesidad y de solicitud de transporte ganan "Usar mi ubicación"; la publicación de productos ya lo tenía.
- **Evaluación de la librería:**
  - `flutter_map` es Flutter puro, BSD-3, mantenida, con marcadores de widgets y capas de polilíneas para rutas futuras;
  - no requiere clave de API;
  - descartada `google_maps_flutter` por la clave y la facturación.
- **Limitación:** la política de uso de las teselas públicas de OSM no es apta para producción con mucho tráfico. Antes de desplegar habrá que contratar un proveedor de teselas o usar uno propio (pendiente, PBI-18).
- **Compatibilidad:** es aditivo.
- **Verificación:**
  - `RealtimeAndMapFlowTest`: consentimiento, sin contactos, redondeo y 401 sin token;
  - integración de la app;
  - Samsung A22: mapa real, marcador y tarjeta, "Ver necesidad" → oferta → contraoferta en vivo → aceptación.


### ADR-048 — Plataforma web de supervisión y trazabilidad; el fiscalizador consulta el detalle por lote (2026-11-26, backend + web_frontend; Sprint 8)
- **Contrato actual:** ADR-042/043. El `REGULATOR` solo veía agregados (`/reports/summary`), sin participantes, precios ni ubicaciones. La web era un conjunto de tablas por recurso.
- **Problema:** el prompt maestro de la plataforma web (Product Owner) pide un centro de monitoreo:
  - el administrador debe ver métricas, actores, mercado con antigüedad, historial y exportación;
  - el **fiscalizador** debe poder reconstruir la historia de un lote ante un problema sanitario: productor, origen, transportista, recorrido, destino y actores.

  Con solo agregados, esto último es imposible.
- **Decisión (cambio explícito del PO):**
  1. **Rol.** El rol `REGULATOR` pasa a llamarse **fiscalizador** en la interfaz. Sigue siendo de solo lectura: no aprueba, no bloquea, no modifica. Ahora accede a `/api/v1/oversight/**`, donde ve nombres de actores, lugares, coordenadas registradas y la trazabilidad completa del lote.
  2. **Privacidad (recortes en el servidor, `OversightAccess`).** El fiscalizador no recibe precios ni montos ni documento. El administrador recibe el documento enmascarado. Nadie recibe teléfono ni correo.
  3. **Agregados en el servidor (`COUNT`/`GROUP BY`).** Los listados se filtran, ordenan y paginan en el servidor. La serie por día se agrupa en Java con la zona de Lima, porque el SQL debe ser portable entre PostgreSQL y H2.
  4. **Historial general.** Es una vista `UNION ALL` sobre los registros existentes: eventos de lote, publicaciones, negociaciones, acuerdos, transportes, entregas y altas. No hay una tabla de actividad nueva ni datos duplicados.
  5. **Etapa logística del lote** (`REGISTERED`, `SCHEDULED`, `IN_TRANSPORT`, `DELIVERED`). Se **deriva** de los transportes registrados del lote y de sus fracciones; no se guarda. `TraceabilityStatus` sigue solo con `ACTIVE`.
  6. **Trazabilidad.** Reúne el historial con ancestros hasta la separación (`LotHistoryService`), el historial de cada fracción, los transportes con sus puntos GPS reales, las entregas y los acuerdos. `missingData` lista lo que no está registrado: no se interpola ni se infiere nada.
  7. **Exportación CSV.** Usa los mismos servicios y filtros que las vistas: UTF-8 con BOM, RFC 4180 y protección contra inyección de fórmulas. Cada exportación queda auditada (ADR-049).
  8. **Tiempo real.** Nuevo tema `/topic/oversight/activity` con avisos sin payload (ADR-046). El fiscalizador ahora puede conectarse, pero solo se suscribe a este tema. La web recarga los agregados por REST, agrupando las ráfagas de avisos.
  9. **Web:**
     - barra lateral por rol: el menú del fiscalizador es reducido;
     - paleta de la marca (AppColors de la app);
     - gráficos SVG propios: líneas, barras ordenadas y barra segmentada, con la paleta categórica validada (`validate_palette.js`: CVD ΔE ≥ 11.8) y una vista de tabla en cada gráfico;
     - mapa con Leaflet 1.9.4 y teselas OSM;
     - STOMP con `@stomp/stompjs` 7.0.0.
     - No se agregaron un enrutador ni una librería de gráficos.
- **Alternativas descartadas:**
  - **Abrir al regulador los endpoints operativos.** Exponen precios y no están pensados para supervisión.
  - **Tabla de actividad poblada por eventos.** Duplica datos y exige migrar el historial existente.
  - **Recharts/Chart.js.** Los gráficos SVG existentes ya cumplían la guía de visualización.
- **Compatibilidad:**
  - Es aditivo. Los endpoints operativos no cambian.
  - La web cambia de rutas (`/panel`, `/mercado/…`, `/trazabilidad/…`); las rutas `/admin/...` anteriores redirigen o siguen funcionando.
  - El `REGULATOR` sigue sin acceso a los endpoints operativos.
- **Verificación:**
  - `OversightFlowTest` (seguridad activa): panel filtrado con conteos exactos, antigüedad, directorio, historial, trazabilidad origen → transportista → GPS → receptor, recortes del fiscalizador, CSV con BOM, comillas y filtros, y auditoría;
  - `RealtimeAndMapFlowTest`: el fiscalizador recibe el aviso vacío y se le cierra la sesión si se suscribe al mercado; el operador no recibe supervisión;
  - pruebas de la web y capturas reales con Chrome contra PostgreSQL.

### ADR-049 — Gestión de datos antiguos: solo lo que no reconstruye trazabilidad, con doble confirmación y auditoría (2026-11-26, backend + web_frontend; Sprint 8)
- **Problema:** el PO pide eliminar información antigua. Las reglas del proyecto prohíben borrar datos sin autorización y sobrescribir el historial (regla 11), y la trazabilidad no puede perder registros.
- **Análisis del modelo (V1–V7):**
  - **Protegidos.** Lotes y eventos (genealogía e historia); transportes, puntos GPS, observaciones y entregas (custodia y recorrido); acuerdos comerciales y logísticos (lo pactado y la propiedad). Las claves foráneas los encadenan con los lotes.
  - **Sin valor de trazabilidad y sin referencias entrantes:**
    - negociaciones terminadas sin acuerdo (REJECTED, CANCELLED, EXPIRED) y sus propuestas;
    - publicaciones cerradas que nunca generaron acuerdos, una vez eliminadas sus negociaciones. Sus filas `product_listing_lots` solo las referencian los acuerdos, que no existen.
- **Decisión:**
  - Eliminación **física** solo de esas tres categorías, en una sola transacción y en orden de dependencias: propuestas → negociaciones → filas de lotes de la publicación → publicaciones.
  - **Salvaguardas:**
    - fecha límite con al menos 30 días de antigüedad (`agroruta.retention.min-age-days`);
    - vista previa obligatoria;
    - el `POST` exige `confirm: true` y el `expectedTotal` de la vista previa: si los datos cambiaron, 409 `RETENTION_PREVIEW_CHANGED` y no se elimina nada;
    - en la web, aviso de acción irreversible y una casilla "Entiendo…".
  - Lo protegido se muestra como conteo, sin opción de eliminarlo.
  - **Auditoría.** Tabla `admin_audit_log` (V8), solo inserción: quién, rol, cuándo, acción, entidad, identificador y detalle. Registra las exportaciones, las eliminaciones, el alta y el cambio de estado de cuentas, y el alta de participantes. No tiene endpoint de borrado y la gestión de datos no la incluye.
- **Alternativas descartadas:**
  - **Soft delete o archivado general.** No reduce volumen y obligaría a filtrar `archived` en todos los servicios operativos.
  - **Borrar lotes o eventos antiguos.** Rompe la trazabilidad.
- **Limitación:** la auditoría se escribe después de que la operación administrativa confirmó su transacción. Si fallara la escritura de la auditoría, la operación ya habría ocurrido. Pendiente: transacción conjunta (PBI-18).
- **Verificación:** `OversightFlowTest` cubre:
  - la fecha muy reciente → 400;
  - la vista previa con 2 registros y la regla "sin negociaciones restantes";
  - `confirm: false` → 400;
  - un total distinto → 409;
  - la eliminación;
  - que la trazabilidad del lote queda idéntica;
  - el registro `DATA_PURGE`.


### ADR-050 — Ficha pública del QR con datos derivados, recorrido reducido y condición estimada (2026-11-26, backend + web_frontend; Sprint 9)
- **Contrato actual (§3):** la ficha pública mostraba producto, origen, fechas, eventos públicos y genealogía, y prohibía cualquier coordenada.
- **Problema:** el prompt "Ajuste mínimo del backend — trazabilidad pública mediante QR" pide que el consumidor vea, sin sesión, el tiempo en mercado, el estado, una condición estimada, el recorrido y las condiciones ambientales.
- **Decisión (mínima y aditiva):**
  1. **Reutilización.** Se reutilizan `publicaccess`:
     - el token opaco de 43 caracteres (sin cambios);
     - el estado `ACTIVE`/`REVOKED`;
     - `GET /api/v1/public/traceability/{token}`;
     - el DTO `PublicTraceabilityResponse`.

     No hay un sistema paralelo ni autenticación nueva.
  2. **Componente nuevo.** `PublicTraceabilityInsights` calcula los datos derivados con **4 consultas fijas** (operaciones, puntos GPS, resumen ambiental con `GROUP BY` y ofertas). No hay N+1: la prueba verifica que el número de consultas no cambia entre 3 y 123 puntos GPS.
  3. **Cambio de contrato sobre coordenadas.** Se publican **solo** los puntos GPS del transporte, reducidos:
     - 2 decimales (unos 1,1 km);
     - sin puntos consecutivos repetidos;
     - como máximo 40 por tramo.

     El origen sigue siendo solo texto. No se publican transportista, placa, conductor, receptor, precisión ni ids.
  4. **Condición estimada.** Es un indicador por tiempo desde la cosecha o la producción, con la confianza declarada. Los demás factores se informan pero no cambian el nivel, porque no hay un modelo de vida útil validado. Nunca afirma inocuidad ni aptitud para consumo. `INSUFFICIENT_DATA` si no hay fechas.
  5. **Tiempo en mercado.** Se mide desde la primera oferta del lote y se documenta que no es la edad del producto.
  6. **Caché.**
     - En memoria, 30 s por token y configurable. En cada acierto se verifica el token por su índice único, así que la revocación es inmediata.
     - En HTTP, `Cache-Control: public, max-age=30`: un navegador o proxy puede servir una copia de hasta 30 s después de una revocación (documentado).
     - Sin Redis.
  7. **Página web pública `/traceability/{token}`.** Es la opción A: la web consume el JSON. `/lote/{token}` sigue funcionando.
     - En la web, la ruta antigua muestra la misma página.
     - En el backend, `/lote/{token}` redirige a `PUBLIC_TRACEABILITY_WEB_URL` si está configurada, para que los QR ya impresos abran la página.
- **Índices revisados:** `uk_public_lot_tokens_token` (único), `ix_tracking_points_timeline`, `ix_environmental_observations_timeline`, `ix_transport_operation_lots_lot` e `ix_product_listing_lots_lot`. No hizo falta una migración.
- **Rate limiting:** no se implementó, para mantener el cambio mínimo. Se recomienda limitar por IP en el proxy inverso (p. ej. Nginx `limit_req`) antes de producción (PBI-18). La caché ya absorbe las ráfagas sobre un mismo QR.
- **CORS:** sigue restringido a `CORS_ALLOWED_ORIGINS`, sin `*`. Para abrir la web desde un teléfono hay que agregar su origen (p. ej. `http://192.168.1.196:5173`).
- **Compatibilidad:** es aditivo.
  - La app de usuario final ignora los campos nuevos y su extracción del token (último segmento) funciona con `/traceability/`.
  - La prueba del Sprint 4 que exigía "ninguna coordenada" se actualizó: ahora verifica que no aparezcan los puntos con `clientPointId` ni la precisión GPS.
- **Verificación:**
  - `PublicTraceabilityQrFlowTest`: token válido, inválido y revocado (aunque esté en caché); datos incompletos sin inventar; privacidad; consultas acotadas; caché; redirección;
  - pruebas web;
  - captura real en ancho de teléfono con LOT-2026-000140.
