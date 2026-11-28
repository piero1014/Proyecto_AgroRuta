# Backend — App_AgroRuta (Java 17 + Spring Boot 4.1.2 + PostgreSQL)

Proyecto Maven en `backend/App_AgroRuta/`, organizado como monolito modular por dominios.
Estado: **Sprint 1 (trazabilidad QR), Sprint 2 (historial y genealogía), Sprint 3 (marketplace de productos y transporte) y Sprint 4 (ejecución logística, GPS, ambiente y entrega)** implementados en el backend. El historial de trabajo está en `../docs/IMPLEMENTATION_LOG.md`.

## Estructura

```text
App_AgroRuta/src/main/java/site/clikplus/App_AgroRuta/
├── common/        config, error (ApiError; 400/403/404/409), web (paginación), commerce (moneda, precios, estados)
├── lots/          lote: entidad, código legible, alta/consulta/listado, división en sublotes, genealogía
├── traceability/  eventos de trazabilidad, movimientos, historial cronológico (con ancestros)
├── publicaccess/  token público opaco, URL del QR, ficha pública (eventos + genealogía), /lote/{token}
├── participants/  (S3) participantes con tipo, capacidades y estado
├── marketplace/   (S3) ofertas y demandas de productos; acuerdos comerciales y reserva de cantidades
├── logistics/     (S3) ofertas y solicitudes de transporte; acuerdos logísticos
├── negotiations/  (S3) cotizaciones, contraofertas, aceptación/rechazo/cancelación/vencimiento, historial
├── transport/     (S4) ejecución del transporte (ciclo de vida, carga por lote) y confirmación de entrega
├── tracking/      (S4) puntos GPS por REST (lotes offline, idempotentes)
└── environment/   (S4) observaciones ambientales con fuente y ámbito
src/main/resources/db/migration/
    ├── V1__create_product_lots_and_public_tokens.sql
    ├── V2__lot_events_and_genealogy.sql
    ├── V3__participants_marketplace_negotiations.sql
    └── V4__transport_execution_tracking_environment.sql
backend/scripts/demo_sprint2.py, demo_sprint3.py, demo_sprint4.py   demos HTTP de los escenarios de aceptación
```

Módulo previsto para sprints posteriores (no creado todavía): `reporting`.

## Modelo de datos

```text
product_lots (id, code, quantity, available_quantity, unit, ..., parent_lot_id → product_lots, root_lot_id → product_lots)
   │ 1..*                                   │ 1..*
public_lot_tokens (token, status)           lot_events (event_type, occurred_at, recorded_at, from/to location,
                                                        actor_name, public_visible, related_lot_id, related_event_id)
```

- `quantity` es la cantidad de origen y no cambia. `available_quantity` es lo que no está asignado a sublotes ni comprometido en acuerdos. `committed_quantity` (S3) es lo comprometido en acuerdos comerciales activos. Los CHECK garantizan `0 ≤ available` y `available + committed ≤ quantity`.

Marketplace (Sprint 3):

```text
participants ─< participant_capabilities
participants ─< product_listings (OFFER | PURCHASE_REQUEST) ─< product_listing_lots >─ product_lots
participants ─< transport_listings (TRANSPORT_OFFER | TRANSPORT_REQUEST)
product_listings | transport_listings ─< negotiations ─< negotiation_proposals (inmutables)
negotiations ─1:1─ commercial_agreements ─< commercial_agreement_lots >─ product_lots   (compraventa)
negotiations ─1:1─ logistics_agreements ──(opcional)── commercial_agreements             (servicio)
```

Ejecución logística (Sprint 4):

```text
logistics_agreements ─< transport_operations (1 no cancelada por acuerdo)
transport_operations ─< transport_operation_lots >─ product_lots   (lote, padre, lote original)
transport_operations ─1:1─ deliveries ─< delivery_lots              (entregado ≤ transportado)
transport_operations ─< tracking_points                             (GPS; no son eventos)
transport_operations ─< environmental_observations                  (sensor / manual / estimación)
hitos (inicio, llegada, entrega) ──> lot_events DISPATCHED / MOVED / DELIVERED / DELIVERY_REJECTED
```
- `parent_lot_id` es el padre directo y `root_lot_id` el lote original. Esto soporta divisiones sucesivas.
- Los eventos son de solo inserción. Las correcciones se registran como `CORRECTION_RECORDED`.

## Requisitos

- JDK 17 (verificado: 17.0.12).
- Maven no es necesario: se usa el wrapper `mvnw` / `mvnw.cmd`.
- PostgreSQL 15+ (verificado con PostgreSQL 17.4 local), o el `docker-compose.yml` incluido.

## Variables de entorno

Ver `App_AgroRuta/.env.example`. Ningún secreto está en el código.

| Variable | Por defecto | Uso |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/agroruta` | JDBC de PostgreSQL |
| `DB_USERNAME` | `agroruta` | Usuario de la BD |
| `DB_PASSWORD` | *(vacío)* | Contraseña de la BD |
| `SERVER_PORT` | `8080` | Puerto HTTP |
| `PUBLIC_TRACEABILITY_BASE_URL` | `http://localhost:8080/lote` | Base de la URL codificada en el QR |
| `LOT_CODE_PREFIX` | `LOT` | Prefijo del código legible |
| `LOT_CODE_ZONE` | `America/Lima` | Zona para el año del código legible |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | Orígenes web permitidos (separados por coma) |
| `SECURITY_ENABLED` | `true` | (Sprint 5) Exige autenticación. Solo se desactiva en las pruebas de los Sprints 1–4 |
| `JWT_SECRET` | *(sin valor; obligatorio)* | (Sprint 5) Clave HS256 de al menos 32 bytes. Sin ella el backend no arranca |
| `JWT_TTL` | `8h` | (Sprint 5) Vigencia del token |
| `BOOTSTRAP_ADMIN_USERNAME` / `BOOTSTRAP_ADMIN_PASSWORD` | *(sin valor)* | (Sprint 5) Primer administrador; se crea al arrancar si no existe ninguno |

## Ejecución

### 1. Base de datos

Con PostgreSQL instalado localmente (lo que se usó en la verificación del Sprint 2):

```sql
CREATE DATABASE agroruta;   -- con el usuario postgres o uno dedicado
```

O con Docker (puerto 5433): `copy .env.example .env`, editar las claves y ejecutar `docker compose up -d`.

Flyway crea y actualiza el esquema al arrancar (V1, V2).

### 2. Arrancar el backend (PowerShell)

```powershell
cd backend/App_AgroRuta
$env:DB_URL = "jdbc:postgresql://localhost:5432/agroruta"
$env:DB_USERNAME = "postgres"
$env:DB_PASSWORD = "<tu-clave>"
# En el equipo de desarrollo, el puerto 8080 lo ocupa Docker Desktop: usar 8081
$env:SERVER_PORT = "8081"
$env:PUBLIC_TRACEABILITY_BASE_URL = "http://localhost:5173/lote"   # página pública de la web (o la IP LAN)
# Sprint 5: seguridad (valores propios; no versionar)
$env:JWT_SECRET = (python -c "import secrets;print(secrets.token_urlsafe(48))")
$env:BOOTSTRAP_ADMIN_USERNAME = "admin"
$env:BOOTSTRAP_ADMIN_PASSWORD = "<clave-del-administrador>"
.\mvnw.cmd spring-boot:run
```

### 3. Pruebas automatizadas

```powershell
.\mvnw.cmd test
```

Usan H2 en memoria en modo PostgreSQL (solo scope `test`) con las mismas migraciones. No requieren PostgreSQL.

### Demos con autenticación (Sprint 5)

Los demos inician sesión como administrador y crean una cuenta OPERATOR (con contraseña aleatoria) por cada participante que registran. Ver `backend/scripts/agroruta_auth.py`.

```powershell
$env:AGRORUTA_ADMIN_USER = "admin"; $env:AGRORUTA_ADMIN_PASSWORD = "<clave-del-administrador>"
```

### 4. Demo del Sprint 2 (con el backend en ejecución)

```powershell
python backend/scripts/demo_sprint2.py http://localhost:8081
```

Ejecuta los 9 criterios de aceptación y una prueba de concurrencia, y termina con `RESULTADO: TODO OK` o con la lista de fallos. **Crea lotes de demostración en la BD configurada.**

### 5. Demo del Sprint 3 (marketplace)

```powershell
python backend/scripts/demo_sprint3.py http://localhost:8081
```

Ejecuta los 13 pasos del criterio de demostración y dos pruebas de concurrencia:
- dos aceptaciones simultáneas sobre la misma cantidad;
- una aceptación en paralelo con la división del mismo lote.

Crea participantes, lotes, publicaciones y acuerdos de demostración.

### 6. Demo del Sprint 4 (ejecución logística)

```powershell
python backend/scripts/demo_sprint4.py http://localhost:8081
```

Ejecuta los 11 criterios de demostración: acuerdo logístico, vehículo, preparación, inicio, GPS por lote offline (desordenado, con reenvío), historial e intervalo, observaciones, llegada, entrega parcial, finalización, eventos y genealogía. Además prueba la concurrencia en la preparación de la carga. Tarda unos 6 segundos, porque espera para simular la sincronización offline.

## Endpoints

| Método | Ruta | Sprint | Respuestas |
|---|---|---|---|
| POST | `/api/v1/lots` | 1 | 201 `LotResponse`; 400 |
| GET | `/api/v1/lots/{id}` | 1 | 200; 404 `LOT_NOT_FOUND` |
| GET | `/api/v1/lots?page=0&size=20` | 1 | 200 `PageResponse` |
| GET | `/api/v1/public/traceability/{token}` | 1, ampliado en 2 | 200 (ficha pública con `events` y `genealogy`); 404 |
| GET | `/lote/{token}` | 1 | 302 a la consulta pública |
| POST | `/api/v1/lots/{id}/events` | 2 | 201 `LotEventResponse`; 400; 404 |
| GET | `/api/v1/lots/{id}/events?includeAncestors=true` | 2 | 200 historial cronológico |
| POST | `/api/v1/lots/{id}/movements` | 2 | 201 (evento `MOVED`); 400; 404 |
| GET | `/api/v1/lots/{id}/movements` | 2 | 200 |
| POST | `/api/v1/lots/{id}/subdivisions` | 2 | 201 `SubdivisionResponse`; 400; 404; 409 `INSUFFICIENT_AVAILABLE_QUANTITY` |
| GET | `/api/v1/lots/{id}/genealogy` | 2 | 200 `GenealogyResponse`; 404 |

**Sprint 3**, con la tabla completa en `../contracts/api-conventions.md`:

| Área | Endpoints |
|---|---|
| Participantes | `POST/GET /api/v1/participants`, `GET /api/v1/participants/{id}` |
| Ofertas y demandas | `POST/GET /api/v1/offers`, `GET /offers/{id}`, `POST/GET /api/v1/purchase-requests`, `GET /purchase-requests/{id}`, `GET /api/v1/product-listings` (búsqueda combinada), `POST /product-listings/{id}/close` |
| Transporte | `POST /api/v1/transport-offers`, `POST /api/v1/transport-requests`, `GET .../{id}`, `GET /api/v1/transport-listings`, `POST /transport-listings/{id}/close` |
| Negociación | `POST /product-listings/{id}/negotiations`, `POST /transport-listings/{id}/negotiations`, `GET /api/v1/negotiations[/{id}]`, `POST /negotiations/{id}/counteroffers \| accept \| reject \| cancel` |
| Acuerdos | `GET /api/v1/commercial-agreements[/{id}]` (filtros `participantId`, `lotId`, `rootLotId`), `POST /commercial-agreements/{id}/cancel`, `GET /api/v1/logistics-agreements[/{id}]`, `POST /logistics-agreements/{id}/cancel` |

**Sprint 4:**

| Área | Endpoints |
|---|---|
| Operación | `POST /api/v1/logistics-agreements/{id}/transport-operations`, `GET /api/v1/transport-operations[/{id}]` (filtros `participantId`, `status`, `logisticsAgreementId`, `lotId`, `rootLotId`) |
| Ciclo de vida | `POST /transport-operations/{id}/assign \| prepare \| start \| arrive \| complete \| cancel` |
| Entrega | `POST /transport-operations/{id}/delivery`, `GET /transport-operations/{id}/delivery` |
| GPS | `POST /transport-operations/{id}/tracking-points` (lote 1–500), `GET .../tracking-points?from=&to=`, `GET .../tracking-points/latest` |
| Ambiente | `POST /transport-operations/{id}/environmental-observations` (lote 1–500), `GET .../environmental-observations?variable=&sourceType=&scope=&from=&to=` |

Los DTO completos están en `../contracts/domain-contracts.md` (§2.1, §3, §4.1, §4.2, §5.1, §6.1–§6.4, §8, §9, §10).

### Ejemplos

```bash
B=http://localhost:8081
# Evento
curl -X POST $B/api/v1/lots/<id>/events -H "Content-Type: application/json" -d '{
  "eventType":"HARVESTED","occurredAt":"2026-11-02T08:00:00-05:00",
  "description":"Cosecha manual en campo","quantity":1000,"unit":"KG"}'
# Movimiento
curl -X POST $B/api/v1/lots/<id>/movements -H "Content-Type: application/json" -d '{
  "origin":{"description":"Fundo Las Palmas, Huaral"},
  "destination":{"description":"Centro de acopio Huacho"},
  "occurredAt":"2026-11-04T10:00:00Z"}'
# División
curl -X POST $B/api/v1/lots/<id>/subdivisions -H "Content-Type: application/json" -d '{
  "parts":[{"quantity":400,"unit":"KG"},{"quantity":350,"unit":"KG"},{"quantity":250,"unit":"KG"}]}'
# Genealogía e historial
curl $B/api/v1/lots/<subloteId>/genealogy
curl "$B/api/v1/lots/<id>/events"
```

## Reglas de negocio implementadas

- Cada lote tiene un ID interno, un código legible y un token público, distintos entre sí. Cada sublote recibe los suyos.
- La división requiere 2 a 50 partes, cantidades > 0 y la misma unidad que el padre, y la suma debe ser ≤ disponible (si no, 409). Se admite división parcial.
- La división bloquea al padre (`SELECT ... FOR UPDATE`): dos divisiones simultáneas no pueden asignar la misma cantidad (verificado en PostgreSQL).
- El sublote hereda producto, origen, productor y las fechas de producción y cosecha. No se reinicia la fecha de cosecha.
- La división registra `SUBDIVIDED` en el padre y `CREATED_FROM_SUBDIVISION` en cada hijo, y es la hora del servidor.
- Los eventos no se editan ni se borran: las correcciones se hacen con `CORRECTION_RECORDED` + `correctsEventId`.
- `occurredAt` no puede ser futuro (tolerancia 5 min). En un sublote, no puede ser anterior a su creación. `recordedAt` lo asigna el servidor.
- `MOVED` registra ubicación y custodia, no propiedad.
- El historial de un sublote incluye los eventos de sus ancestros hasta la división que lo originó.
- La ficha pública muestra solo eventos `publicVisible`, sin coordenadas, actor, UUID, tokens ajenos ni cantidad disponible.

Sprint 3:
- **Participantes:** cada operación valida que el participante exista, esté activo y tenga la capacidad declarada (`actingCapability`), y que esa capacidad esté permitida para la operación. Un transportista puede comprar o vender si tiene esas capacidades.
- **Oferta:** puede referenciar varios lotes. La suma de las líneas debe ser igual a la cantidad, con la misma unidad y producto, y cada línea debe ser ≤ disponible del lote. Las reglas de precio dependen de `FIXED`/`NEGOTIABLE`/`QUOTE_REQUESTED`.
- **Negociación:** las propuestas son inmutables y los turnos alternan. Los estados terminales no admiten cambios. Nadie negocia sobre su propia publicación. Con precio fijo solo se negocia la cantidad. El vencimiento se aplica en la siguiente acción.
- **Aceptación:** es una sola transacción. Bloquea la publicación y luego los lotes, valida el disponible, compromete la cantidad por lote, crea el acuerdo y registra `SALE_AGREED` (privado) en cada lote. Si algo falla, no cambia nada.
- **Sin doble venta:** comparte `availableQuantity` y el bloqueo con la división del Sprint 2. Los CHECK de la BD son la última barrera. Cancelar un acuerdo libera la cantidad.
- **Acuerdo logístico separado del comercial:** no transfiere propiedad ni mueve cantidades. La oferta de transporte no descuenta capacidad; una solicitud se atiende una vez.
- **Sin pagos ni comisiones:** el importe es informativo.

Sprint 4:
- **Transiciones válidas:** `PENDING → ASSIGNED → READY → IN_TRANSIT → ARRIVED → DELIVERED → COMPLETED`; `CANCELLED` solo antes de iniciar. Cada acción la ejecuta su responsable (transportista, receptor, o transportista/contratante para cancelar). Los hitos no pueden ser futuros ni anteriores al hito previo.
- **Carga:** precargada desde el acuerdo comercial vinculado, o definida al preparar. La suma debe ser ≤ cantidad acordada. Por lote: ≤ lo comprometido en el acuerdo comercial (o la cantidad física del lote) menos lo asignado a otras operaciones en curso, con bloqueo de lotes.
- **GPS:** lotes de hasta 500 puntos, en cualquier orden, validados por punto e idempotentes con `clientPointId`. La ventana va del inicio a la llegada; se aceptan sincronizaciones tardías. La "última" se calcula por `capturedAt`. No genera eventos ni toca cantidades.
- **Ambiente:** fuente (sensor físico, lectura manual, estimación) y ámbito (exterior, compartimento). No acepta la temperatura del teléfono ni representa la temperatura del producto.
- **Entrega:** receptor = contratante o comprador vinculado. Entregado ≤ transportado y estado de recepción coherente. Genera `DELIVERED` (público) y `DELIVERY_REJECTED` (privado).
- **Sin efecto comercial:** el transporte no modifica acuerdos comerciales, cantidades comprometidas ni propiedad. Un acuerdo logístico con el transporte iniciado no se cancela.

## Limitaciones conocidas

- **Sin autenticación ni autorización**: los endpoints operativos están abiertos y en el marketplace la identidad se declara con `participantId`. No desplegar fuera de un entorno local.
- Los lotes y los eventos aún no se vinculan con participantes: `producerName` y `actorName` siguen siendo texto libre. Tampoco se valida que quien ofrece un lote sea su propietario.
- (S3) Varias ofertas sobre el mismo lote pueden publicar en conjunto más que su disponible. Solo se protege el compromiso al aceptar.
- (S3) Los acuerdos sobre demandas no vinculan lotes. No existe endpoint para desactivar participantes. La capacidad y la agenda del transporte no se descuentan.
- (S3) La cancelación concurrente de un mismo acuerdo está protegida por bloqueo, pero no se probó con concurrencia real.
- (S4) No hay incidencias en ruta ni cancelación de un transporte iniciado. La entrega no transfiere propiedad ni cierra el acuerdo comercial.
- (S4) El backend no impone el intervalo de captura (`trackingIntervalMinutes` es informativo para el móvil). No hay resumen público del recorrido, mapas ni proveedores meteorológicos integrados.
- (S4) Un reenvío simultáneo del mismo lote GPS puede responder `409 DATA_INTEGRITY_CONFLICT`; al reintentar, esos puntos llegan como duplicados.
- La `description` de un evento público la escribe el usuario y se publica tal cual. Para ocultarla, marcar el evento `publicVisible: false`.
- La consolidación de lotes (`CONSOLIDATED`) y la transferencia de propiedad (`TRANSFERRED`) están reservadas: requieren el marketplace.
- El historial y la genealogía no están paginados.
- No admite `sort` ni filtros en `GET /lots`. Tampoco hay rate limiting en el endpoint público ni endpoint de rotación de token.
- En el equipo de desarrollo, el puerto 8080 está ocupado por Docker Desktop.

## Sprint 5: autenticación, permisos y reportes

- `security/`: cuentas (`user_accounts`, migración V5), login JWT, matriz de permisos (`SecurityConfig`), vínculo de identidad (`IdentityBindingAdvice`) y lecturas privadas (`PrivateResourceAccessInterceptor`).
- `reporting/`: `GET /api/v1/reports/summary` (ADMIN y REGULATOR), agregados sin datos personales.
- Reglas nuevas: solo el transportista envía GPS y observaciones; registrar lotes exige la capacidad `PRODUCER`, `INTERMEDIARY` o `COLLECTOR`; la entrega la confirma el receptor autenticado.
- Contratos: `contracts/api-conventions.md` (sección *Autenticación y permisos*) y `contracts/domain-contracts.md` §11–§12. Decisiones: ADR-042 y ADR-043.
- Prueba: `SecurityFlowTest` (seguridad activa). Las pruebas de los Sprints 1–4 corren con `agroruta.security.enabled=false` (solo en `src/test/resources`).
- Limitaciones: sin renovación de token ni cierre de sesión en el servidor (el token vence según `JWT_TTL`); sin recuperación de contraseña ni cambio de contraseña por el usuario; sin límite de intentos de login.

## Sprint 6: auto-registro y perfil (ADR-044)

- **`POST /api/v1/auth/register`** (público): crea en una sola transacción:
  - el participante (rol `PRODUCER`, `CARRIER` o `COLLECTOR`);
  - su perfil privado;
  - una cuenta `OPERATOR` con usuario = correo.

  Responde `201` con el mismo cuerpo que el login. El login acepta el correo o el usuario.
- **`GET /api/v1/profile` y `PUT /api/v1/profile`** (solo OPERATOR): perfil propio. Las reglas por rol se validan en `ProfileService`.
- **Migración V6:**
  - tabla `participant_profiles`, con correo único;
  - `user_accounts.username` pasa a VARCHAR(120).

  Los datos de contacto nunca salen en `/participants`, en las búsquedas, en los reportes ni en la ficha pública.
- **Prueba:** `RegistrationProfileFlowTest`, con la seguridad activa. Comparte contexto con `SecurityFlowTest`.
- **Contratos:** `contracts/domain-contracts.md` §13 y `contracts/api-conventions.md`.
- **Limitaciones:**
  - el registro es abierto, sin verificación de correo, captcha ni límite de intentos (PBI-18);
  - `reputation` es siempre `null`;
  - no hay almacenamiento de fotos.
- **Ojo con `spring-boot-devtools`:** si el backend está en ejecución con `spring-boot:run`, compilar o ejecutar `mvnw test` lo reinicia y Flyway aplica las migraciones nuevas a la BD configurada.

## Sprint 7: tiempo real (STOMP) y mapa (ADR-046, ADR-047)

- **WebSocket:**
  - endpoint `ws://localhost:8081/ws` (STOMP, sin SockJS); CONNECT con la cabecera `Authorization: Bearer <token>`;
  - temas `/topic/market/{offers|purchase-requests|transport-requests|transport-offers}` y eventos privados en `/user/queue/events`;
  - detalle en `contracts/realtime-events.md`.
- **Publicación:** la hacen los controladores después de persistir (`realtime/RealtimePublisher`). La seguridad del CONNECT/SUBSCRIBE está en `realtime/config/WebSocketConfig`.
- **Mapa:** `GET /api/v1/map/participants` devuelve solo a quienes activaron `showOnMap` (migración V7). Además, `latitude`/`longitude` se agregaron a los resúmenes de búsqueda.
- **Prueba:** `RealtimeAndMapFlowTest`, con servidor real en puerto aleatorio y cliente STOMP. `.\mvnw.cmd test` → 17/17.
- **Dependencia nueva:** `spring-boot-starter-websocket`. Al agregar dependencias, el reinicio de devtools **no** basta: detén y vuelve a lanzar `mvnw spring-boot:run`.
- **Limitaciones:**
  - broker en memoria, una sola instancia; para varias haría falta un relay STOMP;
  - sin notificaciones push con la app cerrada.


## Sprint 8: supervisión, trazabilidad para fiscalización, CSV, auditoría y datos antiguos (ADR-048, ADR-049)

- **Migración V8:** tabla `admin_audit_log` e índices. Se aplica sola al arrancar.
- **`GET /api/v1/oversight/**`** (ADMIN y REGULATOR, solo lectura):
  - `dashboard`, `product-types`, `listings` (filtros y antigüedad);
  - `participants` y `participants/{id}`;
  - `activity` y `activity/summary` (historial general);
  - `lots`, `lots/by-code/{code}` y `lots/{id}/traceability`;
  - `map`;
  - `export/{listings|participants|activity|lots}` y `export/lots/{id}/traceability` (CSV).
  - Detalle en `contracts/domain-contracts.md` §15.
  - El fiscalizador no recibe precios ni documentos; nadie recibe teléfono ni correo.
- **`/api/v1/admin/**`** (solo ADMIN): `audit-log`, `data-retention/preview` y `data-retention/purge` (§16).
  - Solo se eliminan las negociaciones terminadas sin acuerdo y las publicaciones cerradas sin acuerdos.
  - Lotes, eventos, transportes, GPS, entregas, acuerdos y auditoría están protegidos.
  - Configuración: `agroruta.retention.min-age-days` (por defecto 30).
- **WebSocket:** el tema `/topic/oversight/activity` (ADMIN y REGULATOR) recibe un aviso sin payload por cada evento.
- **CORS:** expone `Content-Disposition`, para el nombre de los CSV.
- **Prueba:** `oversight/OversightFlowTest`. `.\mvnw.cmd test` → 18/18.


## Sprint 9: trazabilidad pública mediante QR (ADR-050)

- **Endpoint público** (sin autenticación): `GET /api/v1/public/traceability/{token}`. Responde 404 `PUBLIC_TRACEABILITY_NOT_FOUND` si el token no existe, fue revocado o está mal formado.
- **Token:** 43 caracteres Base64 URL (`[A-Za-z0-9_-]`), generados con `SecureRandom`. No contiene el ID interno. Al revocarse deja de resolver de inmediato.
- **URL del QR:** `<PUBLIC_TRACEABILITY_BASE_URL>/<token>`. Para la página web pública:
  - `PUBLIC_TRACEABILITY_BASE_URL=http://<host-web>:5173/traceability` en desarrollo, `https://<dominio>/traceability` en producción;
  - opcional: `PUBLIC_TRACEABILITY_WEB_URL=<misma base>`, para que los QR antiguos `/lote/{token}` del backend redirijan a la página.
- **Información pública:**
  - producto, código del lote, estado, fechas de registro, cosecha y producción, y origen (texto);
  - tiempo en mercado (no es la edad del producto);
  - condición estimada (indicador orientativo; no certifica inocuidad);
  - eventos públicos con título;
  - recorrido GPS reducido (unos 1 km, máximo 40 puntos por tramo);
  - resumen ambiental (mínimo, máximo y promedio por variable, ámbito y fuente).
  - Sin precios, transportista, placa, contactos ni ids. Detalle en `contracts/domain-contracts.md` §3.1.
- **Caché:** `PUBLIC_TRACEABILITY_CACHE_SECONDS` (30 por defecto; 0 la desactiva) y `Cache-Control: public, max-age=30`.
- **Rendimiento:** 4 consultas fijas para los datos derivados, independientes de la cantidad de puntos o lecturas.
- **Rate limiting:** se recomienda en el proxy inverso; no está en la aplicación.
