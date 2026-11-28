# Bitácora de implementación

Actualizar este archivo durante el trabajo. No inventar actividades ni resultados.

## Registro por sesión

- Fecha:
- Sprint:
- Agente/subproyecto:
- Objetivo de la sesión:
- Archivos creados/modificados:
- Funcionalidad implementada:
- Contratos utilizados o modificados:
- Comandos ejecutados:
- Resultado de ejecución:
- Problemas encontrados:
- Decisiones tomadas:
- Pendientes:
- Evidencia para Sprint Review:

## Ejemplo de formato (rellenar solo cuando se ejecute)

### Sesión — AAAA-MM-DD — Backend
- Objetivo: implementar registro de lote.
- Archivos:
- Comandos:
- Resultado:
- Pendientes:

---

### Sesión — 2026-11-07 — Backend (Sprint 1, trazabilidad QR)

- **Sprint:** 1 — Incremento de trazabilidad QR.
- **Agente/subproyecto:** backend (`backend/App_AgroRuta`).
- **Objetivo de la sesión:** alta de lote, persistencia, token público opaco, URL pública del QR y consulta pública.
- **Estado inicial encontrado:** proyecto Spring Initializr sin código de dominio (Spring Boot 4.1.2, Java 17, solo `data-jpa`, `postgresql` y `devtools`; paquete `site.clikplus.App_AgroRuta`). Las carpetas `app_movil_operacion`, `app_movil_usuario_final` y `web_frontend` solo contienen su `CLAUDE.md`. Se reutilizó el proyecto existente sin regenerarlo.
- **Archivos modificados:**
  - `backend/App_AgroRuta/pom.xml`: se agregaron `spring-boot-starter-webmvc`, `spring-boot-starter-validation`, `spring-boot-starter-flyway`, `flyway-database-postgresql`, y en test `spring-boot-starter-webmvc-test` y `h2`. Se completaron `name` y `description`.
  - `backend/App_AgroRuta/src/main/resources/application.properties`: configuración por variables de entorno.
  - `backend/App_AgroRuta/src/main/java/.../AppAgroRutaApplication.java`: `@ConfigurationPropertiesScan`.
  - `backend/App_AgroRuta/.gitignore`: se ignora `.env`.
  - `contracts/domain-contracts.md` (§2.1 y nota en §3) y `contracts/api-conventions.md` (endpoints implementados, códigos de error, QR, paginación). Los cambios son aditivos.
  - `docs/DECISION_LOG.md` (ADR-010 a ADR-015), `docs/SCRUM/SPRINT_BACKLOG.md`, `docs/SCRUM/PRODUCT_BACKLOG.md`, `docs/SCRUM/DAILY_LOG.md`.
- **Archivos creados** (bajo `backend/App_AgroRuta/src/main/java/site/clikplus/App_AgroRuta/`):
  - `common/config/{ClockConfig,CorsConfig,CorsProperties}.java`, `common/error/{ApiError,GlobalExceptionHandler,ResourceNotFoundException,BusinessValidationException}.java`, `common/web/PageResponse.java`, `common/util/Quantities.java`.
  - `lots/domain/{ProductLot,LotUnit,TraceabilityStatus}.java`, `lots/repository/ProductLotRepository.java`, `lots/service/{LotService,LotCodeGenerator,LotProperties}.java`, `lots/web/LotController.java`, `lots/web/dto/{CreateLotRequest,LocationRequest,LocationResponse,LotResponse,LotSummaryResponse}.java`.
  - `publicaccess/domain/{PublicLotToken,PublicTokenStatus}.java`, `publicaccess/repository/PublicLotTokenRepository.java`, `publicaccess/service/{PublicTokenService,PublicTraceabilityService,PublicTraceabilityProperties}.java`, `publicaccess/web/PublicTraceabilityController.java`, `publicaccess/web/dto/PublicTraceabilityResponse.java`.
  - Recursos: `src/main/resources/db/migration/V1__create_product_lots_and_public_tokens.sql`, `src/test/resources/application.properties` (H2 en modo PostgreSQL), `src/test/java/.../lots/LotTraceabilityFlowTest.java`.
  - `backend/App_AgroRuta/.env.example`, `backend/App_AgroRuta/docker-compose.yml`, `backend/README.md`.
- **Funcionalidad implementada:** `POST /api/v1/lots`, `GET /api/v1/lots/{id}`, `GET /api/v1/lots` (paginado), `GET /api/v1/public/traceability/{token}`, `GET /lote/{token}` (302). Errores con la estructura `ApiError` del contrato.
- **Contratos utilizados:** `contracts/api-conventions.md` y `contracts/domain-contracts.md` (ProductLot, PublicTraceability). No se usó `realtime-events.md`, porque WebSocket está fuera de alcance.
- **Comandos ejecutados:**
  - `java -version` → 17.0.12. `mvn` no está en el PATH; se usa `mvnw.cmd`.
  - `psql -w -U postgres -h localhost` → PostgreSQL 17 en ejecución, pero requiere una contraseña que no está disponible en la sesión.
  - `docker info` → el daemon de Docker Desktop no estaba en ejecución.
  - `docker compose config -q` (con `POSTGRES_PASSWORD` de prueba) → archivo válido.
  - `.\mvnw.cmd -q -B test` → **6 pruebas, 0 fallos, 0 errores** (`AppAgroRutaApplicationTests` 1, `LotTraceabilityFlowTest` 5) sobre H2 con la migración Flyway V1 aplicada.
- **Resultado de ejecución:** compila; el contexto Spring arranca; la migración Flyway se aplica; los endpoints responden según el contrato en MockMvc.
- **Problemas encontrados:**
  - Dos heredocs Bash largos fallaron al parsear (no llegaron a ejecutarse). Solución: los archivos se crearon con la herramienta de escritura o mediante un script.
  - Aviso de Flyway: H2 2.4.240 es más nueva que la versión verificada (2.3.232). Solo afecta a las pruebas.
  - **No se verificó el arranque contra PostgreSQL real** (no había credenciales disponibles y Docker estaba detenido). Es la primera tarea a ejecutar antes de la demo.
- **Decisiones tomadas:** ADR-010 a ADR-015.
- **Pendientes:** verificar `spring-boot:run` con PostgreSQL; autenticación y autorización; módulo de participantes (`producerParticipantId` y capacidad); eventos de trazabilidad (PBI-05); división de lotes (PBI-06); endpoint de rotación de token; filtros y `sort` en el listado; rate limiting del endpoint público; catálogo de `productType` y `unit`.
- **Integración con otros componentes:** ninguna app cliente existe todavía. Las apps deben consumir los contratos de `contracts/domain-contracts.md` §2.1. Para probar desde un celular, `PUBLIC_TRACEABILITY_BASE_URL` debe usar la IP LAN del PC.
- **Evidencia para Sprint Review:** salida de `mvnw test`, y `curl` del alta y de la consulta pública con el backend en ejecución (ver `backend/README.md`).

---

### Sesión — 2026-11-07 — Backend (Sprint 2, historial y genealogía de lotes)

- **Sprint:** 2 — Historial de trazabilidad y genealogía.
- **Agente/subproyecto:** backend (`backend/App_AgroRuta`).
- **Sprint Goal:** registrar eventos y movimientos de un lote, consultar su historial cronológico y conservar la trazabilidad al dividirlo en sublotes.
- **Numeración de PBI:** el pedido del sprint usaba PBI-05..10. En `PRODUCT_BACKLOG.md`, PBI-07..10 ya corresponden al marketplace, así que no se renumeraron. Correspondencia usada: eventos = PBI-05, división = PBI-06, historial = PBI-20, movimientos = PBI-21, genealogía = PBI-22, ficha pública ampliada = PBI-23 (los cuatro últimos se agregaron al Product Backlog).
- **Pendiente del Sprint 1 resuelto:** se creó la base `agroruta` en el PostgreSQL 17.4 local (usuario `postgres`; la contraseña la dio el usuario y se usó solo como variable de entorno en los comandos, no se escribió en ningún archivo). `spring-boot:run` aplicó V1 correctamente.
- **Archivos creados** (bajo `backend/App_AgroRuta/src/main/java/site/clikplus/App_AgroRuta/`):
  - `traceability/domain/{LotEvent,LotEventType,LotEventSource,EventLocation}.java`
  - `traceability/repository/LotEventRepository.java`
  - `traceability/service/{LotEventService,LotHistoryService}.java`
  - `traceability/web/LotTraceabilityController.java`, `traceability/web/dto/{CreateLotEventRequest,CreateMovementRequest,LotEventResponse}.java`
  - `lots/service/{LotSubdivisionService,LotGenealogyService,LotFamily}.java`
  - `lots/web/dto/{SubdivideLotRequest,SubdivisionResponse,GenealogyResponse}.java`
  - `common/error/BusinessConflictException.java`
  - `src/main/resources/db/migration/V2__lot_events_and_genealogy.sql`
  - `src/test/java/.../lots/LotHistoryAndGenealogyFlowTest.java`
  - `backend/scripts/demo_sprint2.py` (demo HTTP reproducible del escenario de aceptación)
- **Archivos modificados:**
  - `lots/domain/ProductLot.java`: `availableQuantity`, `rootLotId`, fábrica `subLotOf`, `allocateForSubdivision`, `touch`, UUID asignado en la aplicación (`Persistable`).
  - `lots/repository/ProductLotRepository.java`: `findByIdForUpdate` (bloqueo pesimista) y `findByRootLotId...`.
  - `lots/service/LotService.java`: registra `LOT_REGISTERED` al crear un lote.
  - `lots/web/LotController.java`: `/subdivisions` y `/genealogy`; las respuestas suman `availableQuantity` y `rootLotId`.
  - `lots/web/dto/{LotResponse,LotSummaryResponse,LocationRequest}.java`.
  - `publicaccess/service/PublicTraceabilityService.java` y `publicaccess/web/dto/PublicTraceabilityResponse.java`: eventos públicos y genealogía.
  - `common/error/GlobalExceptionHandler.java`: respuesta 409.
  - Contratos: `contracts/domain-contracts.md` (§2.1 nota, §3, §4.1, §4.2) y `contracts/api-conventions.md` (endpoints del Sprint 2, código 409).
  - Docs: `backend/README.md`, `docs/DECISION_LOG.md` (ADR-016..021), `docs/SCRUM/{SPRINT_BACKLOG,PRODUCT_BACKLOG,DAILY_LOG}.md`.
- **Migración V2:** agrega `available_quantity` y `root_lot_id` (con valores para los lotes existentes), `ck_product_lots_available_range`, `fk_product_lots_root`, índices, y la tabla `lot_events` con sus FK e índice `(lot_id, occurred_at, recorded_at)`.
- **Comandos ejecutados y resultado real:**
  - `psql -U postgres -h localhost` → PostgreSQL 17.4. `CREATE DATABASE agroruta;` → OK.
  - `mvnw spring-boot:run` (Sprint 1, puerto 8080) → V1 se aplicó en PostgreSQL, pero el arranque **falló: el puerto 8080 estaba ocupado** por Docker Desktop (`com.docker.backend`/`wslrelay`). No se detuvo ese proceso; las verificaciones se hicieron con `SERVER_PORT=8081`.
  - `mvnw test` (1.ª ejecución) → 1 fallo: `SUBDIVIDED` y `CREATED_FROM_SUBDIVISION` tenían el mismo instante y el orden del historial combinado no era determinista. Se corrigió con un desempate causal por profundidad (ADR-020).
  - `mvnw test` (2.ª ejecución) → **9 pruebas, 0 fallos** (contexto 1, Sprint 1: 5, Sprint 2: 3) sobre H2 con V1+V2.
  - `mvnw spring-boot:run` con `SERVER_PORT=8081` → **V2 aplicada sobre la BD con V1, `ddl-auto=validate` OK, Tomcat en 8081**.
  - `python -I backend/scripts/demo_sprint2.py http://localhost:8081` → **TODO OK**: los 9 criterios de aceptación más la concurrencia (dos divisiones simultáneas de 600 kg sobre 1000 kg → [201, 409], disponible final 400).
  - `curl /lote/{token}` → 302 hacia la consulta pública. `psql` confirmó `flyway_schema_history` v1 y v2 con éxito, y los CHECK presentes.
- **Datos que quedaron en la BD local `agroruta`:** 7 lotes de demostración (LOT-2026-000001 a 000007) creados por el script. No son datos reales.
- **Pendientes:** autenticación y autorización; módulo de participantes (`actorName` es texto libre); consolidación de lotes (requiere relación N:M); reservas y ventas sobre `availableQuantity` (marketplace); paginación de historial y genealogía para familias grandes; advertir en las apps que la `description` de un evento público es visible; rotación de tokens; consumo de los nuevos endpoints en las apps (no existen todavía).
- **Integración con otros componentes:** `app_movil_operacion`, `app_movil_usuario_final` y `web_frontend` siguen sin código; no se modificaron. Los contratos que deben consumir están en `contracts/domain-contracts.md` §2.1, §3, §4.1 y §4.2.
- **Evidencia para Sprint Review:** salida de `mvnw test` y de `demo_sprint2.py` contra PostgreSQL (ver `backend/README.md`).

---

### Sesión — 2026-11-07 — Backend (Sprint 3, marketplace agropecuario)

- **Sprint Goal:** conectar productores, intermediarios y transportistas mediante publicaciones, cotizaciones, contraofertas y acuerdos, en dos mercados (productos y transporte). Solo publicación y negociación: sin GPS ni ejecución logística.
- **Numeración de PBI:** se respetaron los existentes (PBI-07 a PBI-12) y se agregaron PBI-24 (participantes) y PBI-25 (negociación y acuerdo de transporte). No se renumeró nada.
- **Módulos nuevos** (bajo `backend/App_AgroRuta/src/main/java/site/clikplus/App_AgroRuta/`):
  - `participants/`: `domain/{Participant,ParticipantType,ParticipantCapability,ParticipantStatus}`, `repository/ParticipantRepository`, `service/ParticipantService`, `web/ParticipantController`, `web/dto/ParticipantDtos`.
  - `marketplace/`: `domain/{ProductListing,ProductListingLot,ProductListingType,CommercialAgreement,CommercialAgreementLot}`, `repository/{ProductListingRepository,CommercialAgreementRepository}`, `service/{ProductListingService,CommercialAgreementService}`, `web/{ProductListingController,CommercialAgreementController}`, `web/dto/{ProductListingDtos,AgreementDtos}`.
  - `logistics/`: `domain/{TransportListing,TransportListingType,LogisticsAgreement}`, `repository/{TransportListingRepository,LogisticsAgreementRepository}`, `service/{TransportListingService,LogisticsAgreementService}`, `web/TransportListingController`, `web/dto/TransportDtos`.
  - `negotiations/`: `domain/{Negotiation,NegotiationProposal,NegotiationStatus,NegotiationMarket,ProposalTerms}`, `repository/NegotiationRepository`, `service/{NegotiationService,NegotiationExpiredException}`, `web/NegotiationController`, `web/dto/NegotiationDtos`.
  - `common/commerce/{Currency,PricingBasis,PriceMode,ListingStatus,AgreementStatus,BusinessCalendar}`, `common/error/{ValidationErrors,ForbiddenOperationException}`, `common/web/Paging`.
- **Archivos modificados:**
  - `lots/domain/ProductLot.java` (`committedQuantity`, `commitForSale`, `releaseCommitment`).
  - `lots/web/LotController.java` y `lots/web/dto/{LotResponse,LotSummaryResponse}.java` (campo `committedQuantity`).
  - `traceability/domain/LotEventType.java` (`SALE_AGREED`, `SALE_AGREEMENT_CANCELLED`) y `traceability/domain/LotEvent.java` (`withRelatedOperation`, `asPrivate`).
  - `common/error/GlobalExceptionHandler.java` (403, `CONCURRENT_MODIFICATION`, `DATA_INTEGRITY_CONFLICT`).
  - Contratos: `contracts/domain-contracts.md` (§5.1, §8, §9, §10) y `contracts/api-conventions.md`.
  - Docs: `backend/README.md`, `docs/DECISION_LOG.md` (ADR-022..027), `docs/SCRUM/*`.
- **Migración V3** `V3__participants_marketplace_negotiations.sql`: crea las tablas `participants`, `participant_capabilities`, `product_listings`, `product_listing_lots`, `transport_listings`, `negotiations`, `negotiation_proposals`, `commercial_agreements`, `commercial_agreement_lots` y `logistics_agreements`; agrega `product_lots.committed_quantity` (default 0) y los CHECK de cantidades. No modifica datos ni eventos existentes.
- **Pruebas y verificación (resultados reales):**
  - `mvnw compile` (1.ª vez) → error de compilación: referencia `this::` a un método estático en `ProductListingService`. Se corrigió.
  - `mvnw test` → **12 pruebas, 0 fallos** (Sprints 1–2: 9; `MarketplaceFlowTest`: 3, que cubren el escenario completo, las reglas de capacidad y validación, y el vencimiento de una propuesta).
  - `mvnw spring-boot:run` con PostgreSQL 17.4 en el puerto 8081 → **V3 aplicada sobre la BD con V1/V2 y sus datos; `ddl-auto=validate` OK**.
  - `python -I backend/scripts/demo_sprint3.py http://localhost:8081` → **TODO OK**: pasos 1–13 y concurrencia A (dos aceptaciones de 600 kg sobre 1000 kg → [200, 409], lote disp. 400 / comp. 600) y B (aceptación de 1000 kg en paralelo con la división del mismo lote → aceptación 200, división 409).
  - `python -I backend/scripts/demo_sprint2.py http://localhost:8081` → **TODO OK** (sin regresión del Sprint 2).
  - `psql` → `flyway_schema_history` v1, v2 y v3 aplicadas con éxito; CHECK `ck_product_lots_committed_range`, `ck_product_listings_quantities`, `ck_product_listing_lots_quantities` y `ck_negotiations_subject` presentes.
- **Problemas y decisiones durante la implementación:**
  - Se detectó y corrigió **antes de probar** una carrera en la cancelación de acuerdos: el acuerdo se leía antes de bloquear la publicación, así que dos cancelaciones podían liberar la cantidad dos veces. Ahora se lee el `listingId` por proyección, se bloquea la publicación y después se carga el acuerdo con bloqueo. Esta carrera concreta no se probó con concurrencia real.
  - Una contraoferta nueva no tenía `id` en la respuesta hasta el flush (cascade a un elemento nuevo de la colección). Se agregó `flush()`.
- **Datos que quedaron en la BD local `agroruta`:** participantes, publicaciones, negociaciones y acuerdos creados por los scripts de demo (todos con "(demo)" en el nombre), y lotes LOT-2026-000008 en adelante. No son datos reales.
- **Pendientes:** autenticación y autorización (hoy la identidad se declara con `participantId`); endpoint para activar o desactivar participantes; controlar lo publicado entre varias ofertas del mismo lote; vincular lotes en acuerdos sobre demandas; agenda y capacidad temporal del transporte; ejecución logística y GPS (Sprint 4); notificaciones (WebSocket, PBI-16); consumo en las apps.
- **Integración con otros componentes:** `app_movil_operacion`, `app_movil_usuario_final` y `web_frontend` siguen sin código; no se modificaron. El contrato para integrar el marketplace está en `contracts/domain-contracts.md` §5.1, §8, §9 y §10, y en `contracts/api-conventions.md`.

---

### Sesión — 2026-11-07 — Backend (Sprint 4, gestión logística y seguimiento)

- **Sprint Goal:** ejecución logística de los acuerdos de transporte, seguimiento GPS periódico, observaciones ambientales y confirmación de entrega.
- **Numeración de PBI:** se usaron los existentes PBI-13 (operación y puntos GPS) y PBI-14 (consulta del seguimiento). Se agregaron PBI-26 (ciclo de vida del transporte), PBI-27 (observaciones ambientales) y PBI-28 (confirmación de entrega). No se renumeró nada.
- **Módulos nuevos** (bajo `backend/App_AgroRuta/src/main/java/site/clikplus/App_AgroRuta/`):
  - `transport/`: `domain/{TransportOperation,TransportOperationStatus,TransportOperationLot,Delivery (+DeliveryLot),ReceptionStatus}`, `repository/{TransportOperationRepository,DeliveryRepository}`, `service/TransportOperationService`, `web/TransportOperationController`, `web/dto/TransportOperationDtos`.
  - `tracking/`: `domain/{TrackingPoint,TrackingSource}`, `repository/TrackingPointRepository`, `service/TrackingService`, `web/TrackingController`, `web/dto/TrackingDtos`.
  - `environment/`: `domain/{EnvironmentalObservation,EnvironmentalVariable,MeasurementUnit,MeasurementSource,MeasurementScope}`, `repository/EnvironmentalObservationRepository`, `service/EnvironmentalObservationService`, `web/EnvironmentalObservationController`, `web/dto/EnvironmentDtos`.
  - `common/web/BatchResult.java`.
- **Archivos modificados:**
  - `logistics/service/LogisticsAgreementService.java`: la cancelación se bloquea si el transporte inició; si no inició, cancela la operación.
  - `traceability/domain/LotEventType.java` (`DELIVERY_REJECTED`).
  - Contratos: `contracts/domain-contracts.md` §6.1–§6.4 (incluye el cambio documentado en `TrackingPoint`) y `contracts/api-conventions.md`.
  - Docs: `backend/README.md`, `docs/DECISION_LOG.md` (ADR-028..033), `docs/SCRUM/*`.
- **Pruebas creadas:** `src/test/java/.../support/MutableClock.java` (reloj controlado, `@Primary` solo en ese contexto de prueba), `src/test/java/.../transport/TransportExecutionFlowTest.java` y `backend/scripts/demo_sprint4.py`.
- **Migración V4** `V4__transport_execution_tracking_environment.sql`: crea `transport_operations`, `transport_operation_lots`, `deliveries`, `delivery_lots`, `tracking_points` (UNIQUE `(operación, client_point_id)`; CHECK de coordenadas, precisión y velocidad) y `environmental_observations` (UNIQUE `(operación, client_observation_id)`); agrega CHECK de entregado ≤ transportado e intervalo entre 10 y 360. No modifica datos ni eventos existentes.
- **Comandos ejecutados y resultados reales:**
  - `mvnw compile` → OK.
  - `mvnw test` → **14 pruebas, 0 fallos** (Sprints 1–3: 12; `TransportExecutionFlowTest`: 2).
  - `mvnw spring-boot:run` con PostgreSQL 17.4 en el puerto 8081 → **V4 aplicada sobre la BD con V1–V3; `validate` OK**.
  - `python -I backend/scripts/demo_sprint4.py http://localhost:8081` → **TODO OK**. Cubre los 11 criterios y la concurrencia: dos preparaciones de 600 kg sobre un lote de 1000 kg → [200, 409].
  - `demo_sprint2.py` y `demo_sprint3.py` contra el mismo backend → **TODO OK** (sin regresión).
  - `psql` → `flyway_schema_history` v1–v4 aplicadas con éxito; CHECK `ck_tracking_points_*`, `ck_delivery_lots_quantities` y `ck_transport_operations_*` presentes.
- **Problemas encontrados:** ninguna prueba falló en esta sesión. Durante la implementación se acotó un `catch` de la precarga de carga para que solo atrape errores de negocio y no oculte errores de persistencia.
- **Datos que quedaron en la BD local `agroruta`:** participantes "(demo S4)", lotes, acuerdos, 3 operaciones de transporte, 4 puntos GPS, 3 observaciones y 1 entrega de demostración. No son datos reales.
- **Pendientes:** autenticación (hoy la identidad se declara con `participantId`); incidencias y cancelación en ruta; transferencia de propiedad y cierre comercial al entregar; resumen público del recorrido (Etapa 5: hoy no se publica el GPS); notificaciones en vivo (PBI-16); agenda de vehículos y validación del intervalo de captura; las dos paginaciones de consulta tienen `size` ≤ 100; consumo en las apps.
- **Integración con otros componentes:** las apps Flutter y la web siguen sin código; no se modificaron. Los contratos para integrar están en `contracts/domain-contracts.md` §6.1–§6.4 y en `contracts/api-conventions.md`.

---

### Sesión — 2026-11-09 — app_movil_operacion (Sprint 4, reanudación y verificación)

- **Contexto al retomar:** el agente de la app se detuvo el 2026-11-07 a las ~08:42 durante una prueba. La sesión del 2026-11-07 no dejó entrada en esta bitácora (sí en ADR-034..038, `DAILY_LOG.md`, `SPRINT_BACKLOG.md` y `app_movil_operacion/README.md`). La carpeta no es un repositorio Git, así que el estado se reconstruyó con las fechas de modificación de los archivos, la cola SQLite del teléfono y la BD.
- **Punto exacto de la parada:** los últimos archivos modificados (08:42) eran `lib/features/tracking/tracking_controller.dart` y `test/tracking_sync_test.dart`: la corrección de ADR-036 (no crear un punto si ya existe otro con el mismo `capturedAt`) y el temporizador propio que pide una lectura cuando se cumple el intervalo sin puntos, con dos pruebas nuevas. Tras ese cambio no se había vuelto a ejecutar la prueba de integración contra el backend real. Además, en el teléfono quedó un transporte de prueba en `IN_TRANSIT` (`aa6f627c-…`, iniciado el 2026-11-07 08:18), con la captura GPS en curso y el backend detenido.
- **Qué se encontró en el teléfono (evidencia real, no generada en esta sesión):** la cola local tenía 61 puntos de esa operación. Del 2026-11-07 08:18 a 08:53 se recibieron en vivo. De 09:00 a ~17:50 siguieron capturándose cada ~10 min (6 por hora) con el backend apagado, y se guardaron como pendientes (`attempts` llegó a 556: un reintento cada 60 s durante ~9 h). Después hay un hueco hasta un punto aislado el 2026-11-08 13:45. Al abrir la app hoy, los 51 pendientes se enviaron en un solo lote (`receivedAt` 2026-11-09 02:29:14). No se perdió ni se duplicó ningún punto, y ninguno se borró localmente.
- **Corrección de código (1 defecto encontrado en el teléfono):**
  - **Síntoma:** al iniciar la operación `520b4ce4-…` (`startedAt` 07:39:07.57Z), la app guardó un punto con `capturedAt` 07:32:12Z, la última lectura de la operación anterior, tomada en modo avión. Lo hizo 160 ms después del inicio. El backend lo rechazó ("capturedAt: fuera del periodo del transporte") y quedó `REJECTED` en el teléfono.
  - **Causa:** al suscribirse, `Geolocator.getPositionStream` entrega primero la última posición conocida. La deduplicación por `capturedAt` es por operación, y el filtro de ráfagas se reinicia en `stopTracking`, así que ninguno de los dos la descartaba.
  - **Corrección:** `TrackingController.startTracking(..., {startedAt})` recibe el `startedAt` que devuelve el backend, lo guarda en `settings` (`activeTrackingStartedAt`) para reanudar, y `_onFix` descarta las lecturas anteriores a esa hora. Es la misma regla que valida el backend; se usa la hora del servidor, no la del reloj del teléfono.
  - **Archivos modificados:** `lib/features/tracking/tracking_controller.dart`, `lib/core/storage/local_database.dart` (clave nueva), `lib/features/transport/screens/transport_detail_screen.dart` (3 llamadas), `test/tracking_sync_test.dart` (prueba nueva), `test/integration/backend_sprint4_test.dart` (pasa `startedAt`).
  - **Verificación:** `flutter analyze` sin problemas; `flutter test` 19 OK; integración contra el backend real OK; APK reinstalado. En el teléfono, la operación `72368d4f-…` (iniciada 03:07:08.45) tiene un solo punto (03:07:10.17), ningún rechazado y `activeTrackingStartedAt` guardado. Esto no demuestra que el proveedor reenviara la lectura en caché en ese intento: el caso exacto lo cubre la prueba unitaria nueva.
  - No se modificaron el backend ni los contratos.
- **Comandos ejecutados y resultados reales:**
  - `flutter analyze` → sin problemas.
  - `flutter test` → 18 pruebas OK, 1 omitida (la de integración, si falta `AGRORUTA_BACKEND_URL`).
  - Backend: `mvnw spring-boot:run` (puerto 8081, PostgreSQL 17.4; Flyway validó v1–v4, sin migraciones nuevas).
  - `$env:AGRORUTA_BACKEND_URL="http://localhost:8081"; flutter test test/integration` → **OK**. Recorre el flujo de punta a punta: lista, creación, transiciones inválidas, asignación, preparación con exceso rechazado, inicio, 4 puntos sin red → un lote al reconectar, reenvío con 2 duplicados, historial/última/intervalo, observaciones, llegada, sincronización tardía (1 aceptado, 1 rechazado), entrega con 3 rechazos esperados, PARTIAL, finalización y eventos.
  - `flutter build apk --debug` → OK.
  - `python -I tool/seed_demo_sprint4.py http://localhost:8081` → acuerdo logístico `e6803e4b-…` (datos de demostración).
  - App en Samsung Galaxy A22 (SM-A225M, Android 13) por USB con `adb reverse tcp:8081 tcp:8081`, manejada con `adb shell input`/`uiautomator`. Cada resultado se contrastó con `psql`.
- **Pruebas en el dispositivo (2026-11-09):**
  1. Arranque: OK. Reabre la sesión persistida (participante y transporte activo) y sincroniza la cola.
  2. Consulta de transportes: OK (lista desde el backend; acuerdos sin operación y operaciones).
  3. Detalle: OK. Los botones habilitados coinciden con `allowedActions`.
  4. Acciones por estado: OK. Con el acuerdo `e6803e4b-…`: intervalo 5 → bloqueado en la app ("entre 10 y 360"); intervalo 10 → PENDING; asignar XYZ-789 → ASSIGNED; preparar (carga precargada 600 + 300 kg) → READY; iniciar → IN_TRANSIT, servicio en primer plano de geolocator activo (`isForeground=true`) y primer punto GPS en el backend.
  5. GPS real: OK. *Capturar ahora* → (-11.97941, -77.08929) ±13,4 m, `DEVICE_GPS`, `clientPointId` UUID, `capturedAt` 02:31:22.041 y `receivedAt` 02:31:23.404.
  6. Sin conexión: OK. Modo avión y `adb reverse --remove` → 2 capturas reales (±10,9 m y ±10,6 m) quedan "Pendientes: 2", "sin conexión — guardando en el teléfono".
  7. Sincronización: OK. Se restauró `adb reverse` y se desactivó el modo avión sin pulsar *Sincronizar*: ambos puntos llegaron en un lote (`receivedAt` idéntico 02:32:43) con su `capturedAt` original. 64 puntos en el backend, sin duplicados.
  8. Llegada y entrega: OK. *Registrar llegada* detiene la captura → ARRIVED. Entrega con 600/600 y 290/300 kg: la app sugiere PARTIAL y bloquea el envío sin observaciones; con la observación → `deliveries.reception_status=PARTIAL`.
  9. Finalización: OK. COMPLETED; la app muestra "ninguna (estado terminal)". Eventos: DISPATCHED, MOVED y DELIVERED públicos; DELIVERY_REJECTED (10 kg) privado.
  - Captura periódica automática con la pantalla apagada (operación `520b4ce4-…`, teléfono en *Dozing*): puntos a las 02:39:09 (inicio), 02:49:10 y 02:59:11, recibidos 1 s después de cada captura (±16,3, ±14,5 y ±14,4 m). Intervalo de 10 min respetado sin interacción. Después: llegada, entrega ACCEPTED y COMPLETED desde el teléfono.
  - Tras finalizar, el servicio de geolocator deja de estar en primer plano.
  - Vista *Recorrido GPS*: no se refresca sola. Mostraba la lectura de las 02:39 hasta que se pulsó *Sincronizar*, y ahí mostró la de las 02:59 (mejora pendiente).
- **Problemas encontrados (sin corregir en esta sesión):**
  - El 2026-11-07, el proceso de la app terminó ~18:10 sin intervención registrada, y la captura se detuvo hasta reabrir la app. Causa probable: optimización de batería de Samsung/Android, que cierra el proceso pese al servicio en primer plano. No se pudo confirmar, porque el logcat de esa fecha ya no existe. Mitigación pendiente: solicitar la exclusión de la optimización de batería o documentar el ajuste manual en el teléfono.
  - Con el backend caído, el reintento cada 60 s no tiene espera creciente (556 intentos en ~9 h). Funciona, pero conviene usar un backoff.
  - La vista *Recorrido GPS* no se actualiza sola mientras está abierta.
  - `adb shell input text` no admite paréntesis (limitación de la herramienta de prueba, no de la app).
- **Datos que quedaron en la BD local `agroruta`:** participantes, lotes y acuerdos "(demo app S4)" de la semilla y de la prueba de integración. La operación `aa6f627c-…` quedó COMPLETED con 64 puntos. Las operaciones `520b4ce4-…` y `72368d4f-…` también se crearon en el teléfono; quedaron COMPLETED. La app no tiene ningún transporte activo. No son datos reales.
- **Integración:** app ↔ backend del Sprint 4 verificada en el dispositivo y con la prueba automatizada. `web_frontend` y la app de usuario final no se tocaron.

---

### Sesión — 2026-11-09 (2) — web_frontend, app_movil_usuario_final y lotes en app_movil_operacion

- **Pedido:** completar, según los prompts de `docs/agent-prompts/`, lo que faltaba en los módulos. `web_frontend/` y `app_movil_usuario_final/` solo contenían su `CLAUDE.md`. A la app operativa le faltaba su primera entrega (registro de lote y QR).
- **Contratos:** se usaron solo endpoints documentados. No hay endpoint de reportes para el regulador, así que se calculan en el navegador y se propone el endpoint en ADR-039 (contrato actual, problema, cambio, componentes y compatibilidad). No se modificaron contratos ni backend.

**web_frontend (Vite 6.3.5 + React 19.1 + TypeScript 5.8; Node 22.17)**
- **Archivos creados:** `package.json`, `tsconfig.json`, `vite.config.ts`, `vitest.integration.config.ts`, `index.html`, `.env.example`, `.gitignore`, `README.md`.
  - `src/api/{client,types,endpoints}.ts` y `src/lib/{aggregate,route,format}.ts`.
  - `src/components/{common,QrCode,RouteMap}.tsx` y `src/router.tsx`.
  - `src/pages/{Lots,LotDetail,Transports,TransportDetail,Participants,Regulator,PublicLot}Page.tsx`, `src/App.tsx`, `src/main.tsx`, `src/styles.css`.
  - Pruebas: `src/lib/lib.test.ts`, `src/pages/pages.test.tsx`, `src/test/{setup,fakeBackend}.ts` y `src/api/backend.integration.test.ts`.
- **Dependencias:** `react`, `react-dom` y `qrcode`. En desarrollo: `vite`, `@vitejs/plugin-react`, `typescript`, `vitest`, `@testing-library/react`, `@testing-library/jest-dom`, `jsdom` y los tipos.
- **Comandos y resultados:**
  - `npm install` → OK.
  - `npm run typecheck` → sin errores.
  - `npm test` → **15 OK**. Dos fallos iniciales eran de la prueba, no de la app: `es-PE` formatea "1,000" y la comparación de coordenadas necesitaba tolerancia de coma flotante.
  - `npm run build` → OK (JS de 249 kB, 79 kB gzip).
  - `npm run test:integration` contra el backend real → **3 OK**, tras activar `globals` en su configuración.
  - En Chrome headless con `vite` en 5173 y el backend en 8081 (CORS real):
    - lotes, detalle con QR, ficha pública `/lote/:token` y regulador renderizan con datos reales;
    - el transporte `aa6f627c-…` muestra los 64 puntos GPS del teléfono con el tramo sin capturas del 07/11.
  - Ajuste tras ver las capturas: el marcador de inicio del recorrido se dibuja sobre el de fin (si coinciden, ambos se ven).

**app_movil_usuario_final (Flutter 3.41.6, Android, `site.clikplus.agroruta_consulta`)**
- **Archivos:** proyecto creado con `flutter create --org site.clikplus --project-name agroruta_consulta --platforms android .`.
  - Código: `lib/main.dart`, `lib/core/{public_api,public_traceability}.dart`, `lib/screens/{home,scanner,lot}_screen.dart`.
  - Manifiestos: permisos de cámara e Internet; HTTP sin TLS solo en debug.
  - `README.md`. Pruebas: `test/consulta_test.dart` y `test/integration/backend_public_test.dart`. Se eliminó la prueba de ejemplo.
- **Dependencias:** `http` y `mobile_scanner` 7.5.
- **Resultados:**
  - `flutter analyze` → sin problemas.
  - `flutter test test/consulta_test.dart` → **7 OK**.
  - Integración contra el backend real → **OK**: crea un lote, lo consulta por el token de su URL y comprueba que no expone el id interno ni las coordenadas, y que un token inexistente da `NotFoundFailure`.
  - `flutter build apk --debug --dart-define=API_BASE_URL=http://localhost:8081` → OK.

**app_movil_operacion — registro de lote y QR**
- **Archivos creados:** `lib/features/lots/{lot_models,lot_screens}.dart`, `test/lots_test.dart`, `test/integration/backend_lots_test.dart`.
- **Archivos modificados:** `lib/app_services.dart` (`LotApi`), `transport_list_screen.dart` (botón *Lotes*), `pubspec.yaml` (`qr_flutter` 4.1) y `README.md`.
- **Resultados:**
  - `flutter analyze` → sin problemas.
  - `flutter test` → **22 OK**. Un fallo inicial era de la prueba: `then(onError:)` con tipo incorrecto; se cambió a try/catch.
  - Integración → **2 OK**: el transporte de punta a punta sigue en verde, y el registro de lote, consulta, listado, ficha pública y rechazo del backend (fecha futura) también.
  - `flutter build apk --debug` → OK.

- **Backend para las pruebas:** arrancado en 8081 con `PUBLIC_TRACEABILITY_BASE_URL=http://localhost:5173/lote`, para que los QR nuevos abran la ficha de la web. Los lotes anteriores conservan su URL (`http://localhost:8081/lote/...`), que el backend redirige al JSON.
- **Pruebas en el dispositivo (Samsung A22, Android 13, por USB con `adb reverse` de 8081 y 5173):**
  1. **App operativa, registro de lote:**
     - Lista de lotes desde el backend: OK.
     - Formulario vacío: errores por campo, incluida la regla "cosecha o producción".
     - Registro de MANGO/KENT 750 kg en Motupe → `201`. La app mostró `LOT-2026-000090`, el QR y `http://localhost:5173/lote/7a4o…`.
  2. **Web en el PC:** detalle de ese lote con su QR.
  3. **App de consulta, escaneo con la cámara** del QR en la pantalla del PC:
     - leyó la URL (quedó en el campo de inicio) y mostró la ficha de `LOT-2026-000090`: Mango · KENT, productor, origen, cosecha, 750 kg, evento "Lote registrado" y la nota ambiental;
     - token bien formado pero inexistente → "Código no encontrado", sin *Reintentar*;
     - texto mal formado → "El código no es válido", sin consultar al backend.
  4. **Defecto de UX encontrado y corregido:** en el formulario de lote, los errores de un campo seguían visibles después de corregirlo, hasta reenviar. Ahora se borran al editar ese campo o al elegir una fecha. Verificado en el teléfono (desaparece "Obligatorio" del producto y los demás errores se mantienen); `flutter analyze` sin problemas y 22 pruebas OK.
- **Datos de demostración creados:** lotes "(demo web)", "(demo app consulta)" y "(demo app operación)", y un nuevo transporte de la prueba de integración. No son datos reales.
- **Pendientes:**
  - endpoint de reportes (ADR-039);
  - autenticación y autorización reales para separar administrador y regulador;
  - mapa georreferenciado del recorrido;
  - en la app operativa: eventos, movimientos, divisiones, marketplace y negociación;
  - vista web de publicaciones y acuerdos;
  - WebSocket (fuera de alcance por ahora).

---

### Sesión — 2026-11-09 (3) — Sprint 5: autenticación, permisos, reglas de negocio, reportes y gráficas (backend, web, app operativa)

- **Pedido:** avanzar web, móvil, autenticación, reglas de negocio, reportes, gráficas y permisos, según los `CLAUDE.md`.
- **Contratos:** antes de implementar se documentó el cambio en ADR-042 (autenticación y permisos: contrato actual, problema, cambio, componentes afectados y compatibilidad) y ADR-043 (reportes; reemplaza la propuesta de ADR-039). Después se actualizaron `contracts/api-conventions.md` (sección *Autenticación y permisos*, códigos de error nuevos) y `contracts/domain-contracts.md` §11–§12. **Es un cambio incompatible** para los clientes operativos, que ahora deben enviar el token; los DTO existentes no cambiaron (solo se agregó `registeredByParticipantId` al lote).

**Backend**
- **Dependencias:** `spring-boot-starter-security` y `spring-boot-starter-oauth2-resource-server` (JWT HS256 con Nimbus; sin librerías externas adicionales).
- **Migración V5** `V5__user_accounts_and_lot_registrant.sql`:
  - `user_accounts`: usuario único; rol `ADMIN`, `REGULATOR` u `OPERATOR`; CHECK de que solo el operador tiene `participant_id` (FK a participantes); estado.
  - `product_lots.registered_by_participant_id`.
- **Archivos nuevos:**
  - `security/domain/{UserAccount,UserRole,UserStatus}` y `security/repository/UserAccountRepository`.
  - `security/config/{SecurityProperties,SecurityConfig}`: matriz de permisos, 401/403 con `ApiError`, verificación de cuenta activa en cada petición.
  - `security/service/{Actor,CurrentActor,TokenService,AuthService,UserAccountService (+ administrador inicial),AuthenticationFailedException}`.
  - `security/web/{AuthController,UserController,IdentityBindingAdvice,PrivateResourceAccessInterceptor,dto/AuthDtos}`.
  - `reporting/{service/ReportService,web/ReportController,web/dto/ReportSummary}`.
  - Prueba: `src/test/.../security/SecurityFlowTest.java`.
- **Archivos modificados:**
  - `lots/domain/ProductLot`, `lots/service/LotService` (capacidad requerida y registrante), `lots/web/LotController` y `lots/web/dto/LotResponse`;
  - `tracking/service/TrackingService` y `environment/service/EnvironmentalObservationService` (solo el transportista);
  - `common/error/GlobalExceptionHandler` (401 `INVALID_CREDENTIALS`);
  - `application.properties` (variables de seguridad), `src/test/resources/application.properties` (seguridad desactivada solo para las pruebas de los Sprints 1–4), `.env.example`, `pom.xml` y `README.md`.
- **Scripts:** `backend/scripts/agroruta_auth.py` (nuevo). Los demos de los Sprints 2–4 y `app_movil_operacion/tool/seed_demo_sprint4.py` inician sesión como administrador y crean una cuenta OPERATOR por participante; la semilla imprime las cuentas (contraseñas aleatorias, solo en consola).
- **Comandos y resultados:**
  - `mvnw compile` → OK.
  - `mvnw test` → **15 pruebas, 0 fallos** (14 previas + `SecurityFlowTest`). Un primer intento falló por un error mío: inserté el campo nuevo entre `@Transient` y `newEntity`, y Hibernate exigió la columna `new_entity`. Corregido.
  - `spring-boot:run` contra PostgreSQL 17.4 → **V5 aplicada**, administrador inicial creado.
  - `demo_sprint2.py`, `demo_sprint3.py` y `demo_sprint4.py` con la seguridad activa → **TODO OK** los tres.
  - CORS: el preflight de `POST /auth/login` con `Authorization` desde `http://localhost:5173` → 200 con los encabezados correctos.

**Web**
- **Nuevos:** `src/auth.tsx` (sesión en `sessionStorage`, 401 → login), `components/charts.tsx` (KPI, columnas, barras ordenadas, tooltip, tabla alternativa) y las páginas `LoginPage`, `ReportsPage`, `UsersPage` y `MarketplacePage`.
- **Modificados:** `api/client.ts` (Bearer, POST, 401), `api/types.ts`, `api/endpoints.ts`, `App.tsx` (áreas por rol), `main.tsx`, `ParticipantsPage` (alta), `styles.css` y `README.md`.
- **Eliminados:** `pages/RegulatorPage.tsx` y `lib/aggregate.ts`; los agregados ahora vienen del servidor.
- **Gráficos:** se siguió la guía dataviz. La paleta (slots 1–2) se validó con `validate_palette.js` y todas las verificaciones pasaron.
- **Resultados:**
  - `tsc -b` → sin errores.
  - `vitest` → **20 OK**.
  - `test:integration` contra el backend real → **4 OK**: administrador, regulador, transportes, marketplace y acceso sin token.
  - `build` → OK.
  - Chrome headless (DevTools Protocol), con login real por el formulario: panel con gráficos y datos reales, marketplace, usuarios y detalle del transporte del teléfono.
- **Ajustes tras ver las capturas:** se tradujo el estado `PENDING` de las negociaciones y los estados del marketplace, y el enlace *Ver tabla* ya no se parte en dos líneas.

**App operativa**
- **Nuevos:** `features/auth/{auth_api,login_screen}.dart`, `test/auth_test.dart` y `test/support/auth_harness.dart` (cliente HTTP que pone el token del participante que actúa).
- **Modificados:**
  - `core/api/{api_client (Bearer y 401),api_exception (unauthorized)}`, `core/ui/error_presenter`, `core/storage/local_database` (claves de sesión);
  - `app_services.dart` (nueva `Session`), `main.dart` (login como pantalla raíz), `transport_list_screen` y `settings_screen` (cerrar sesión);
  - `delivery_screen` (solo el receptor autenticado), `transport_detail_screen` (texto) y las pruebas de integración (arnés).
- **Eliminado:** `features/participants/participant_select_screen.dart`, reemplazado por el login.
- **Resultados:**
  - `flutter analyze` → sin problemas.
  - `flutter test` → **27 OK**. Un fallo inicial era de la prueba, que cerraba la BD antes de que terminara el logout asíncrono.
  - Integración real → **2 OK**: el transporte de punta a punta y el registro de lote, ahora con cuentas.
- **Teléfono (Samsung A22, Android 13):**
  - la sesión antigua sin token lleva al login;
  - contraseña incorrecta → "Usuario o contraseña incorrectos";
  - transportista: crea, asigna, prepara, inicia (GPS sincronizado con el token) y registra la llegada;
  - *Confirmar entrega* como transportista → "La entrega la confirma el receptor… desde su propia cuenta";
  - cierra sesión e ingresa el receptor → entrega ACCEPTED;
  - la app se cerró y al reabrirla la sesión del receptor se restauró;
  - cierra sesión e ingresa el transportista → COMPLETED.

**App de usuario final:** sin cambios en la app; la prueba de integración prepara el lote con una cuenta productora → OK.

- **Datos de desarrollo:** cuentas `demo-*`, `it-*`, `web-*` y `consulta-*`, y participantes y lotes "(demo …)" en la BD local. El administrador local se creó con variables de entorno que no están versionadas.
- **Pendientes:**
  - renovación de token y cierre de sesión en el servidor;
  - cambio y recuperación de contraseña;
  - límite de intentos de login;
  - auditoría de accesos;
  - en la app: marketplace, negociación, eventos y divisiones;
  - en la web: modo oscuro de los gráficos y un mapa georreferenciado;
  - WebSocket (PBI-16).

## 2026-11-25 — Sprint 6 (fases 2 y 3 del prompt maestro): identidad visual, registro por rol, perfil y marketplace en la app operativa

**Alcance acordado con el Product Owner:**
- registro abierto;
- ingreso con correo o usuario;
- en esta sesión, solo las fases 2 (identidad y base de UI) y 3 (marketplace para los tres roles).

Mapa, vehículos como entidad y WebSocket quedan para los siguientes incrementos.

**Backend** (cambio mínimo y aditivo, ADR-044):
- **Nuevos:**
  - `db/migration/V6__participant_profiles_and_self_registration.sql`;
  - `participants/domain/{ParticipantProfile,RegistrationRole,DocumentType}`;
  - `participants/repository/ParticipantProfileRepository`, `participants/service/ProfileService`;
  - `participants/web/{ProfileController,dto/ProfileDtos}`, `security/service/RegistrationService`;
  - prueba `security/RegistrationProfileFlowTest`.
- **Modificados:**
  - `AuthController` (`POST /auth/register`) y `AuthDtos` (`RegisterRequest`; `LoginRequest.username` ≤ 120);
  - `SecurityConfig` (registro público; `PUT /profile` para OPERATOR);
  - `UserAccount` (largo 120), `Participant` (`rename`).
- **`.\mvnw.cmd test` → 16/16 OK.**
  - Primer fallo: la prueba nueva y `SecurityFlowTest` comparten la BD H2 en memoria, y un administrador de arranque distinto impedía crear el otro.
  - Solución: usar las mismas propiedades de prueba, para que compartan contexto.
- **Efecto observado en el entorno local:** el backend que el usuario tenía en ejecución en el puerto 8081 (con `spring-boot-devtools`) se reinició solo al compilar las clases. Flyway aplicó V6 a la BD local `agroruta` a las 20:52 (comprobado en `flyway_schema_history`).

**App operativa:**
- **Nuevos:**
  - `core/theme/{app_colors,app_theme}.dart`, `core/ui/components.dart` (AppLogo, SplashView, StatusBadge, PrimaryButton, SecondaryButton, LoadingState, EmptyState, ErrorState, SectionHeader, InfoPill, QuickAction, AppCard, ReputationLabel) y `core/util/catalog.dart` (productos, precios, fechas);
  - `features/auth/register_screen.dart`, `features/profile/{profile_models,profile_form,profile_screen}.dart`;
  - `features/market/{market_models,market_api}.dart`;
  - `features/market/widgets/{market_cards,proposal_sheet}.dart` (ProductCard, NeedCard, TransportCard, NegotiationCard, ParticipantName);
  - `features/market/screens/{market,create_offer,create_need,create_transport_request,listing_detail,negotiation,my_listings}_screen.dart`;
  - `features/activity/activity_screen.dart`, `features/map/map_screen.dart`, `features/home/home_shell.dart`;
  - `assets/branding/agroruta_logo.png` (logo oficial entregado por el usuario, sin modificar).
- **Modificados:**
  - `main.dart` (splash con logo, tema y HomeShell), `app_services.dart` (`Session.role/profile/register/firstCapability`, `ProfileApi`, `MarketApi`);
  - `core/api/api_client.dart` (`put`), `features/auth/{auth_api,login_screen}.dart` (registro; login con correo y logo), `features/lots/lot_models.dart` (`registeredByParticipantId`);
  - `pubspec.yaml` (asset y `flutter_launcher_icons` en dev_dependencies), íconos `mipmap-*` regenerados y `AndroidManifest.xml` (etiqueta "AgroRuta").
- **Dependencias:** `flutter_launcher_icons ^0.14.4`, solo de desarrollo.
- **Comandos:** `flutter pub get`, `dart run flutter_launcher_icons`, `flutter analyze`, `flutter test`, `flutter build apk --debug`.
- **Error propio corregido:** al renombrar la etiqueta del `AndroidManifest.xml` con PowerShell, `Get-Content` (ANSI) + `Set-Content -Encoding utf8` codificó dos veces los acentos y agregó BOM. Se revirtió la doble codificación y se escribió sin BOM. Ya no hay caracteres corruptos.
- **Resultados:**
  - `flutter analyze` → sin problemas.
  - `flutter test` → **36 OK**: 27 anteriores + 5 de modelos y validaciones (`market_test.dart`) + 2 de widget de la hoja de propuesta a 360 dp, sin desbordes (`proposal_sheet_test.dart`) + 3 de integración.
  - `flutter build apk --debug` → OK.
- **Integración real** (backend en 8081 + PostgreSQL; `AGRORUTA_BACKEND_URL=http://localhost:8081`):
  - `backend_marketplace_test.dart` → **OK**. Cubre:
    - registro de productor, acopiador y transportista;
    - `409 EMAIL_TAKEN`;
    - login con el correo;
    - lectura y edición del perfil;
    - privacidad de `/participants/{id}`;
    - el acopiador publica una necesidad y el productor la encuentra filtrando por producto;
    - cotización → contraoferta → `409 NOT_YOUR_TURN` → aceptación con acuerdo comercial;
    - `403` a un tercero;
    - solicitud de transporte vinculada al acuerdo, con precio sugerido;
    - oferta del transportista y aceptación con acuerdo logístico; la solicitud queda `FULLY_COMMITTED`.
  - `psql` muestra las tres cuentas con su `registration_role` y las dos negociaciones `ACCEPTED` (2 y 1 propuestas).
  - Las integraciones anteriores (Sprint 4 y lotes) siguen OK.
- **No verificado:** la interfaz en un teléfono, porque no había dispositivo conectado (`flutter devices` solo lista Chrome y Edge). Falta recorrer en Android el registro, la publicación, la negociación entre dos cuentas y el diseño en pantallas pequeñas.
- **Datos de desarrollo:** cuentas `*@demo.agroruta.pe` y publicaciones "(demo S6 …)" en la BD local.
- **Pendientes:**
  - mapa con flutter_map/OSM, que necesita coordenadas en los resúmenes de búsqueda (ADR-045);
  - WebSocket (PBI-16), para reemplazar la consulta periódica;
  - vehículos como entidad;
  - fotos;
  - reputación;
  - límite de intentos y verificación de correo en el registro (PBI-18).

## 2026-11-25 — Sprint 7: mapa del mercado (flutter_map + OSM) y notificaciones WebSocket (STOMP)

**Backend:**
- **Dependencia:** `spring-boot-starter-websocket` (Spring 7.0.10).
- **Nuevos:**
  - `realtime/{RealtimeEvent,RealtimePublisher}`, `realtime/config/WebSocketConfig` (endpoint `/ws`, broker simple, interceptor de CONNECT/SUBSCRIBE/SEND con JWT);
  - `map/MapController` (`GET /map/participants`);
  - `db/migration/V7__profile_show_on_map.sql`;
  - prueba `realtime/RealtimeAndMapFlowTest` (servidor en puerto aleatorio + cliente STOMP real).
- **Modificados:**
  - controladores de publicaciones, negociaciones y operaciones de transporte (publican después de persistir);
  - `ProductListingService`/`TransportListingService` (`summary(id)`; coordenadas en el resumen) y los DTO de resumen (`latitude`/`longitude`);
  - `ParticipantProfile`/`ProfileDtos` (`showOnMap`), `ParticipantProfileRepository`, `UserAccountRepository.findByParticipantId`;
  - `SecurityConfig` (handshake `/ws`).
- **Prueba previa corregida:** `MarketplaceFlowTest` fallaba al azar. Comprobaba que la ficha pública no contuviera `"5.3"` (el precio), y la marca de tiempo `...45.363946Z` lo contenía. Ahora busca `":5.3"`.
- **`.\mvnw.cmd test` → 17/17 OK.**
- **Incidencia del entorno:**
  - al compilar, `spring-boot-devtools` reinició el backend del usuario (puerto 8081) y Flyway aplicó V7 (21:31);
  - el reinicio de devtools no carga jars nuevos, así que el proceso del usuario terminó (puerto libre);
  - se levantó otra instancia con `mvnw spring-boot:run` y las mismas variables de entorno (la clave de la BD solo como variable del proceso), con salida a `scratchpad/backend.log`.

**App operativa:**
- **Dependencias:** `flutter_map ^8.3.2`, `latlong2 ^0.10.1`, `stomp_dart_client ^3.0.1`.
- **Nuevos:**
  - `core/realtime/{realtime_service,realtime_widgets}.dart` (RealtimeService, RealtimeIndicator, mixin RealtimeListener);
  - `features/map/map_screen.dart` (reemplaza el estado vacío);
  - `features/market/widgets/place_field.dart`;
  - pruebas `test/realtime_test.dart` (incluye la reconexión con un cliente STOMP simulado) y `test/integration/backend_realtime_test.dart`.
- **Modificados:**
  - `app_services.dart`: conecta o desconecta el tiempo real con la sesión; temas por rol;
  - `home_shell.dart`: avisos SnackBar, contador y respaldo REST solo sin conexión;
  - mercado (banner "Nueva oportunidad" en vivo e indicador "En vivo");
  - negociación: actualización por evento, que reemplaza la consulta cada 15 s;
  - actividad, detalles de publicación y lista de transportes: recarga por evento;
  - formularios de necesidad y de solicitud de transporte (coordenadas);
  - perfil (`showOnMap`) y modelos (coordenadas, `MapParticipant`).
- **Resultados:**
  - `flutter analyze` → sin problemas.
  - `flutter test` → **43 OK** antes de agregar la prueba de reconexión, que también pasa. Incluye 4 integraciones reales: transporte, lotes, marketplace y tiempo real.
  - En la integración de tiempo real, el único fallo fue de la prueba: buscaba la necesidad como `ACTIVE` después de comprometer los 80 kg. Corregido.
  - `flutter build apk --debug` → OK.

**Teléfono (Samsung A22, Android 13, URL guardada `http://192.168.1.196:8081`):**
- Login con una cuenta productora auto-registrada → Mercado con el indicador **En vivo**.
- Otra cuenta (acopiador, por API) publicó una necesidad con coordenadas → en la pestaña Mapa apareció sola como marcador 🍌 en Chorrillos, con el aviso "Nueva publicación en el mapa".
- Tarjeta del marcador → *Ver necesidad* → *Ofrecer mi producto* (total S/ 420.00).
- El acopiador contraofertó por API → la contraoferta apareció sola en la negociación abierta, en unos 3 s, con "Te toca responder" y el aviso.
- *Aceptar* → "Acuerdo registrado" con *Solicitar transporte*; el detalle pasó a "Comprometido · 0 kg por cubrir".
- Actividad y Perfil revisados.
- **Correcciones de UI tras verlo en el teléfono:**
  - el botón "Mi ubicación" quedaba tapado por la tarjeta del marcador;
  - el perfil no mostraba si la persona es visible en el mapa.
- **No probado en el teléfono:**
  - la reconexión real (cubierta por la prueba con cliente simulado);
  - el transportista ofertando sobre una carga desde la UI (cubierto por integración).
- **Pendientes:**
  - tracking GPS en vivo en el mapa;
  - proveedor de teselas para producción;
  - geocodificación de la búsqueda;
  - relay STOMP si hay varias instancias del backend;
  - notificaciones push con la app cerrada (fuera de alcance: WebSocket solo funciona con la app abierta).


## 2026-11-26 — Sprint 8: plataforma web de administración, monitoreo, trazabilidad y fiscalización (ADR-048, ADR-049)

**Pedido:** "PROMPT MAESTRO — PLATAFORMA WEB AGRO RUTA". Dashboard, métricas, mercado con antigüedad, actores, historial, trazabilidad por lote con línea temporal y mapa, CSV, datos antiguos, auditoría y WebSocket, para ADMIN y FISCALIZADOR.

**Análisis previo (qué existía):**
- **Web:**
  - panel de reportes agregados;
  - listas de lotes, transportes y marketplace con identificadores;
  - usuarios y participantes;
  - gráficos SVG propios;
  - mapa del recorrido en SVG sin mapa base.
- **Backend:** reportes agregados. El `REGULATOR` solo veía agregados.
- **Faltaba:**
  - métricas por actor y antigüedad de publicaciones;
  - directorio con contadores;
  - historial general;
  - etapa del lote y trazabilidad compuesta;
  - exportación, auditoría y gestión de datos;
  - tiempo real en la web.

**Backend (`backend/App_AgroRuta`):**
- **Migración `V8__admin_audit_log_and_oversight_indexes.sql`:** tabla `admin_audit_log` e índices por fecha y participante. Aplicada en la base local `agroruta`.
- **`oversight/`:**
  - `OversightSql`: SQL portable, etapa derivada del lote, rangos de fechas de Lima y `LIKE` escapado;
  - `OversightAccess`: recortes por rol;
  - `DashboardService`, `ListingOversightService`, `DirectoryService`;
  - `ActivityService`: UNION ALL con títulos en español;
  - `LotOversightService`: búsqueda, trazabilidad y mapa;
  - `CsvWriter`, `ExportService`;
  - `OversightController`: `/api/v1/oversight/**`;
  - `web/dto/OversightDtos`.
- **`administration/`:** `AuditService`, `DataRetentionService`, `AdminController` (`/api/v1/admin/**`).
- **Archivos modificados:**
  - `SecurityConfig`: `/oversight/**` para ADMIN y REGULATOR; `/admin/**` para ADMIN;
  - `UserController` y `ParticipantController`: auditoría;
  - `RealtimePublisher`: tema `/topic/oversight/activity`;
  - `WebSocketConfig`: el REGULATOR conecta y solo se suscribe a supervisión;
  - `CorsConfig`: expone `Content-Disposition`.
- **Pruebas:**
  - nueva `oversight/OversightFlowTest`;
  - `RealtimeAndMapFlowTest` ampliada.
  - **Resultado:** `mvnw test` → **18/18 OK**.

**Web (`web_frontend`):**
- **Dependencias:** `leaflet` 1.9.4, `@types/leaflet` 1.9.12 y `@stomp/stompjs` 7.0.0 (versiones exactas).
- **Logo:** `public/agroruta_logo.png`, recortado y reducido a 157×192 desde el logo de la app.
- **Nuevos:**
  - `src/api/oversight.ts` (tipos) y endpoints en `AgroRutaApi`, más `ApiClient.download` para el CSV con token;
  - `src/lib/catalog.ts`, `dates.ts`, `live.ts` (STOMP) y `download.ts`;
  - `src/components/Layout.tsx`: barra lateral por rol y búsqueda global de lote;
  - `src/components/ui.tsx`: KPI, insignias, filtros, rango de fechas con preajustes, exportación y orden;
  - `src/components/GeoMap.tsx` (Leaflet);
  - en `charts.tsx`, `LineChart` (cursor y tooltip) y `SegmentedBar`.
- **Páginas:**
  - `DashboardPage`: administrador y fiscalizador;
  - `ListingsPage`: productos y necesidades con antigüedad;
  - `ActorsPage`: directorio y ficha;
  - `ActivityPage`: historial, línea temporal y tabla;
  - `LotSearchPage`;
  - `LotTracePage`: origen, cadena del recorrido, mapa, línea temporal, movimientos, transportes, acuerdos y genealogía;
  - `OversightMapPage`;
  - `ExportPage`;
  - `DataManagementPage`: datos antiguos y auditoría.
- **`App.tsx`:** rutas nuevas, permisos por rol y rutas antiguas redirigidas.
- **`styles.css`:** rediseño con la paleta de la marca.
- **Pruebas:**
  - `pages.test.tsx` actualizado a las rutas nuevas;
  - nuevo `oversight.test.tsx`.
  - **Resultado:** `npm test` → **27/27 OK**; `tsc -b` y `vite build` OK. Vite advierte por el tamaño del bundle (> 500 kB por Leaflet); no es un error.

**Comandos ejecutados:**
- `./mvnw -o test`;
- `npm install leaflet@1.9.4 @stomp/stompjs@7.0.0` y `npm install -D @types/leaflet@1.9.12`;
- `npx vitest run`, `npx tsc -b` y `npx vite build`.
- Backend con `SERVER_PORT=8081` y web con `VITE_API_BASE_URL=http://localhost:8081`.
- Capturas con Chrome headless por CDP (script en el scratchpad).

**Verificación con datos reales (PostgreSQL local, demos de los Sprints 4 a 7):**
- **Panel:** 41 productores, 32 transportistas, 33 acopiadores y 76 lotes; 9 productos en mercado y 21 vendidos; lotes por etapa: 34 registrados, 4 por despachar, 4 en transporte y 34 entregados; series por día.
- **Trazabilidad de LOT-2026-000140:**
  - origen;
  - salida 25/11 21:54;
  - Transportes Andinos (ABC-123) con 5 puntos GPS dibujados en el mapa;
  - destino Mercado Mayorista;
  - recibió Acopio Lima (parcial);
  - aviso "Sin coordenadas de origen".
- Productos con antigüedad ("Antiguo, hace 17 días"); mapa con 20 orígenes y 2 transportes; CSV descargado con su nombre.
- **Vista del fiscalizador** (cuenta de prueba `fiscal.demo`): menú reducido, búsqueda destacada y sin acceso a gestión.

**Errores encontrados y soluciones:**
- **Productos en inglés:** los títulos del historial mostraban el código ("de milk"). Se agregaron los nombres del catálogo.
- **Nombre del CSV:** el navegador no leía el nombre del archivo; se expuso `Content-Disposition` en CORS.
- **Etiquetas de los gráficos:** las etiquetas finales chocaban con el eje X; se limitó su posición y la última fecha se alinea a la derecha.
- **Promedio de negociación:** "0 h" se muestra como "menos de 6 minutos".
- **Ruta de las capturas:** Git Bash convertía las rutas `/panel` del script de capturas; se usó `MSYS_NO_PATHCONV=1`. Ese primer intento dejó una carpeta de capturas en `C:\c\Users\...\scratchpad\shots`, fuera del proyecto.

**Pendientes:**
- proveedor de teselas para producción;
- regiones normalizadas (las ubicaciones son texto libre: no hay gráfico "por región");
- transacción conjunta de la auditoría;
- paginación por cursor si el historial crece mucho;
- dividir el bundle de la web;
- modo oscuro de la web.


## 2026-11-26 (2) — Sprint 9: trazabilidad pública mediante QR (ADR-050)

**Pedido:** ajuste mínimo del backend para la experiencia pública QR → `/traceability/{token}`.

**Análisis:** ya existían:
- el token opaco de 43 caracteres (`SecureRandom`, Base64 URL) con estado `ACTIVE`/`REVOKED`;
- `GET /api/v1/public/traceability/{token}`, con 404 uniforme;
- el DTO público con eventos y genealogía;
- la redirección `/lote/{token}`;
- la URL configurable `PUBLIC_TRACEABILITY_BASE_URL`;
- los índices necesarios.

Faltaban:
- estado, tiempo en mercado y condición estimada;
- el recorrido y el resumen ambiental;
- títulos para el consumidor y caché;
- una página web pública.

**Backend:**
- **Nuevo:** `publicaccess/service/PublicTraceabilityInsights.java` (4 consultas fijas).
- **Modificados:**
  - `PublicTraceabilityResponse`: campos aditivos y `title` en los eventos;
  - `PublicTraceabilityService`: caché con verificación del token y títulos;
  - `PublicLotTokenRepository`: `existsByTokenAndStatus`;
  - `PublicTraceabilityController`: `Cache-Control` y redirección configurable;
  - `application.properties`: `PUBLIC_TRACEABILITY_WEB_URL` y `PUBLIC_TRACEABILITY_CACHE_SECONDS`.
- **Pruebas:**
  - nueva `publicaccess/PublicTraceabilityQrFlowTest`, que cuenta las sentencias SQL con un `DataSource` envolvente;
  - actualizadas `TransportExecutionFlowTest` (aserción de coordenadas) y `src/test/resources/application.properties` (caché 0 en las pruebas de dominio).
  - **Resultado:** `mvnw test` → **19/19 OK**.

**Web:**
- **Página:** `PublicLotPage` rediseñada para móvil, en `/traceability/:token` y también en `/lote/:token`. Muestra:
  - producto, lote y estado;
  - la condición estimada con sus factores, el aviso y "¿Cómo se calcula?";
  - cosecha, días desde el registro, tiempo en mercado y cantidad;
  - origen, recorrido (tramos y mapa Leaflet con los puntos reducidos), condiciones ambientales e historia con títulos.
- **Tipos:** `types.ts` con los campos opcionales nuevos.
- **Pruebas:** nueva prueba en `pages.test.tsx`. **Resultado:** `npm test` → **28/28 OK** y `tsc -b` OK.

**Verificación real:**
- LOT-2026-000140 por su token: Entregado, Reciente (cosechado hace 1 día), 0 días en mercado, recorrido de 5 puntos GPS, temperatura del compartimento 6,5 °C.
- Captura en 390 px de ancho.

**Limitaciones:**
- sin rate limiting en la aplicación (recomendado en el proxy);
- una copia HTTP de hasta 30 s tras revocar un token;
- la condición estimada no usa modelos por producto (V2, IA fuera del alcance de V1);
- la caché es de una sola instancia.

## 2026-11-26 (3) — Limpieza de datos de prueba en la base local (a pedido del usuario)

- **Motivo:** empezar las pruebas reales con dos teléfonos (Motorola y Samsung) como productor y transportista, sin los datos de demos y pruebas de los Sprints 1–9.
- **Respaldo previo:** `pg_dump` 17, formato custom (23 tablas), en `C:\Users\USER\Documents\agroruta-respaldos\agroruta-antes-de-limpiar-20261126-1551.dump`. Se restaura con `pg_restore --clean -d agroruta <archivo>`.
- **Acción:** en una sola transacción, `TRUNCATE` de todas las tablas de negocio, de `user_accounts` y de `admin_audit_log`. Se reinsertó solo la cuenta `admin`. Se reinició `lot_code_seq`, así que el próximo lote es `LOT-2026-000001`.
- **Datos eliminados:** 65 cuentas, incluidas las manuales `chesquito`, `luiggi`, `piero` y `piero@gmail.com` (el usuario eligió empezar de cero) y la cuenta de prueba `fiscal.demo`; además, 106 participantes y 140 lotes. La auditoría quedó vacía porque también se truncó.
- **Sin cambios:** el esquema, las migraciones (V1–V8 en `flyway_schema_history`) y el código.
- **Verificado:** quedan 0 participantes, 0 lotes, 0 publicaciones y 0 transportes; `admin` inicia sesión.
