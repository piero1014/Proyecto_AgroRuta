# Contratos de dominio iniciales

Los nombres y campos siguientes son una base conceptual para el primer incremento. No implican que todas las entidades deban implementarse en el primer sprint.

## 1. Identificadores

- `id`: UUID interno.
- `code`: código legible y único, por ejemplo `PAL-2026-000001`.
- `publicToken`: token opaco, aleatorio, no secuencial y revocable. No reutilizar el UUID interno como token público.
- `parentLotId`: UUID del lote padre cuando se registra una fracción/sub-lote.

## 2. ProductLot

```json
{
  "id": "uuid",
  "code": "PAL-2026-000001",
  "productType": "AVOCADO",
  "variety": "HASS",
  "quantity": 1000,
  "unit": "KG",
  "productionLocation": {
    "description": "Huaral, Lima, Peru",
    "latitude": -11.495,
    "longitude": -77.207
  },
  "producerName": "Nombre público autorizado",
  "productionDate": "2026-11-01",
  "harvestDate": "2026-11-02",
  "createdAt": "2026-11-02T14:30:00Z",
  "parentLotId": null,
  "traceabilityStatus": "ACTIVE"
}
```

Reglas:
- `quantity` debe ser positiva.
- `unit` es obligatorio.
- No asumir que todo producto se expresa en kg.
- `productionDate` y `harvestDate` pueden tener distinta semántica según el producto; documentar cuál se captura.
- No exponer campos internos ni información personal no autorizada en la consulta pública.

### 2.1 Concreción implementada en Sprint 1 (backend, 2026-11-07)

**Código legible:** formato `<PREFIJO>-<AÑO>-<SECUENCIA 6 dígitos>`, por ejemplo `LOT-2026-000001`. El prefijo es configurable (`LOT_CODE_PREFIX`, por defecto `LOT`), el año es el de registro en `America/Lima` y la secuencia es global (no se reinicia cada año). El ejemplo `PAL-2026-000001` de arriba es ilustrativo; no se genera un prefijo por producto en V1.

**`unit` (enum):** `KG`, `T` (tonelada), `BOX` (caja), `UNIT` (unidad/pieza/cabeza). Un valor distinto se rechaza con `400 MALFORMED_REQUEST`. Ampliar el enum requiere actualizar este contrato.

**`productType` / `variety`:** códigos en mayúsculas `^[A-Z][A-Z0-9_]*$`, máx. 50 (p. ej. `AVOCADO`, `HASS`). Catálogo cerrado pendiente; por ahora el cliente envía el código.

**`traceabilityStatus` (enum):** `ACTIVE` (único valor en Sprint 1).

**CreateLotRequest** — cuerpo de `POST /api/v1/lots`:

```json
{
  "productType": "AVOCADO",
  "variety": "HASS",
  "quantity": 1000,
  "unit": "KG",
  "productionLocation": {
    "description": "Huaral, Lima, Peru",
    "latitude": -11.495,
    "longitude": -77.207
  },
  "producerName": "Nombre público autorizado",
  "productionDate": "2026-11-01",
  "harvestDate": "2026-11-02"
}
```

| Campo | Obligatorio | Regla |
|---|---|---|
| `productType` | Sí | código mayúsculas, ≤ 50 |
| `variety` | No | código mayúsculas, ≤ 50 |
| `quantity` | Sí | > 0, hasta 11 enteros y 3 decimales |
| `unit` | Sí | enum `unit` |
| `productionLocation.description` | Sí | texto ≤ 255 |
| `productionLocation.latitude` / `longitude` | No | [-90, 90] / [-180, 180]; enviar ambas o ninguna |
| `producerName` | Sí | ≤ 150; **se muestra públicamente** como `origin.publicProducerName` |
| `productionDate` / `harvestDate` | Al menos una | fecha `YYYY-MM-DD`, no futura |

`id`, `code`, `createdAt`, `parentLotId` y `traceabilityStatus` los asigna el backend; no se aceptan en el alta. La división de lotes (`parentLotId` no nulo) se implementará en el Sprint 2.

**LotResponse** (respuesta de `POST /api/v1/lots` y `GET /api/v1/lots/{id}`) = `ProductLot` + `publicTraceabilityUrl`:

```json
{
  "id": "uuid",
  "code": "LOT-2026-000001",
  "productType": "AVOCADO",
  "variety": "HASS",
  "quantity": 1000,
  "unit": "KG",
  "productionLocation": { "description": "Huaral, Lima, Peru", "latitude": -11.495, "longitude": -77.207 },
  "producerName": "Nombre público autorizado",
  "productionDate": "2026-11-01",
  "harvestDate": "2026-11-02",
  "createdAt": "2026-11-07T10:59:26.123456Z",
  "parentLotId": null,
  "traceabilityStatus": "ACTIVE",
  "publicTraceabilityUrl": "http://localhost:8080/lote/Xk3...43caracteres"
}
```

`publicTraceabilityUrl` es el contenido exacto que debe codificarse en el QR. Puede ser `null` si el lote no tiene token activo. No se incluye en el listado.

**LotSummaryResponse** (elementos de `GET /api/v1/lots`): `id`, `code`, `productType`, `variety`, `quantity`, `unit`, `locationDescription`, `producerName`, `productionDate`, `harvestDate`, `createdAt`, `parentLotId`, `traceabilityStatus`.

**Obtener el token desde la URL del QR (app usuario final):** el token es el último segmento de la ruta de `publicTraceabilityUrl` (`.../lote/<publicToken>`); con él se llama a `GET /api/v1/public/traceability/{publicToken}`. Formato del token: `^[A-Za-z0-9_-]{20,128}$` (actualmente 43 caracteres).

**Campos añadidos en Sprint 2 (cambio aditivo) a `LotResponse` y `LotSummaryResponse`:**
- `availableQuantity`: cantidad aún no asignada a sublotes. Al crear el lote es igual a `quantity`; se reduce al dividir. `quantity` conserva siempre la cantidad con la que se originó el lote.
- `rootLotId`: UUID del lote original de la genealogía. En un lote original es igual a `id`.
- En los sublotes, `parentLotId` es el UUID del padre directo.

## 3. PublicTraceability

Respuesta pública conceptual:

```json
{
  "lotCode": "PAL-2026-000001",
  "product": {
    "type": "AVOCADO",
    "variety": "HASS"
  },
  "origin": {
    "publicProducerName": "Productor autorizado",
    "locationDescription": "Huaral, Lima, Peru"
  },
  "productionDate": "2026-11-01",
  "harvestDate": "2026-11-02",
  "quantity": {
    "value": 1000,
    "unit": "KG"
  },
  "events": [
    {
      "type": "HARVESTED",
      "occurredAt": "2026-11-02T14:30:00Z",
      "locationDescription": "Huaral, Lima, Peru",
      "description": "Cosecha registrada"
    }
  ],
  "lastUpdatedAt": "2026-11-02T14:30:00Z"
}
```

La respuesta debe incluir solo información expresamente clasificada como pública. No incluir precio de compra/venta, teléfono, correo privado, documentos de identidad, token QR ni información sensible.

**Sprint 1:** la respuesta implementada coincidía con este ejemplo, con `events: []`.

**Sprint 2 (implementado; los cambios son aditivos):**
- `events` contiene los eventos con `publicVisible = true`, en orden cronológico. En un sublote también incluye los eventos de sus ancestros ocurridos hasta la división que lo originó.
- Cada evento público tiene `type`, `occurredAt`, `locationDescription` y `description`, y además `lotCode` (lote al que pertenece el evento), `fromLocationDescription` y `toLocationDescription` (solo en movimientos `MOVED`; en los demás son `null`).
- Nuevo objeto `genealogy`:

```json
"genealogy": {
  "isSubLot": true,
  "originalLotCode": "LOT-2026-000001",
  "parentLotCode": "LOT-2026-000001",
  "lineage": ["LOT-2026-000001"],
  "subLotCount": 0
}
```

`lineage` lista los códigos desde el lote original hasta el padre directo. `subLotCount` es la cantidad de sublotes directos. `lastUpdatedAt` es el mayor valor entre la última actualización del lote y el último `recordedAt` de los eventos mostrados.

**Nunca se exponen públicamente:** `id` ni UUID de lotes, tokens de otros lotes, coordenadas exactas o de origen (`latitude`/`longitude` de lotes, eventos y perfiles), `actorName`, `availableQuantity`, `source`, ids relacionados, eventos con `publicVisible = false`, precios, transportista, placa, conductor, receptor ni contactos.

### 3.1 Datos públicos derivados (Sprint 9, ADR-050; todos los campos son aditivos)

```json
{
  "registeredAt": "2026-11-25T21:54:00Z",
  "status": { "code": "DELIVERED", "label": "Entregado" },
  "timeSinceRegistration": { "days": 1 },
  "marketAge": { "firstPublishedAt": "…", "until": "…", "days": 0, "onMarket": false },
  "conditionEstimate": { "level": "RECENT", "label": "Reciente", "confidence": "MEDIUM", "referenceType": "HARVEST",
    "referenceDate": "2026-11-25", "elapsedDays": 1, "factors": ["Cosechado hace 1 día", "…"], "method": "…", "disclaimer": "…" },
  "route": { "legs": [ { "status": "COMPLETED", "statusLabel": "Entregado", "originDescription": "Huaral, Lima",
    "destinationDescription": "Mercado Mayorista de Lima", "startedAt": "…", "arrivedAt": "…", "deliveredAt": "…",
    "durationMinutes": 95, "registeredPoints": 123,
    "points": [ { "latitude": -11.5, "longitude": -77.21, "capturedAt": "…", "label": "Primer punto registrado" } ] } ],
    "precisionNote": "Coordenadas aproximadas (≈1 km)…" },
  "environment": [ { "variable": "AIR_TEMPERATURE", "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT", "sourceType": "PHYSICAL_SENSOR",
    "measured": true, "min": 6.5, "max": 8.5, "average": 7.5, "count": 2, "firstCapturedAt": "…", "lastCapturedAt": "…",
    "interpretation": "… No representa la temperatura interna del producto." } ]
}
```

Cada evento público agrega `title`, un texto para el consumidor (p. ej. "Salida hacia el transporte"). `type` no cambia.

**Alcance:** el lote y sus ancestros hasta su separación (lo que el consumidor tiene en la mano). No incluye otras fracciones.

**`status`:** etapa derivada de los transportes no cancelados.

| `status.code` | Cuándo |
|---|---|
| `IN_TRANSPORT` | algún transporte está en tránsito o ya llegó |
| `SCHEDULED` | algún transporte está por despachar |
| `DELIVERED` | algún transporte se entregó o se completó |
| `REGISTERED` | no hay transportes |

**`marketAge`:** tiempo en mercado. **No es la edad del producto.**
- Se cuenta en días calendario de Lima desde la primera oferta (`OFFER`) que incluye el lote o su ancestro.
- Termina hoy si alguna oferta sigue `ACTIVE`, o en el último cierre o compromiso.
- Es `null` si el lote nunca se ofreció.

**`conditionEstimate`:** indicador orientativo de frescura.
- Días desde `harvestDate` o, si no se registró, desde `productionDate`:

| Días | `level` | Etiqueta |
|---|---|---|
| 0–3 | `RECENT` | Reciente |
| 4–7 | `NORMAL` | Normal |
| 8–15 | `PROLONGED` | Prolongado |
| más de 15 | `EXTENDED` | Muy prolongado |

- `confidence` es `MEDIUM` con fecha de cosecha y `LOW` con fecha de producción.
- Sin fechas: `level = INSUFFICIENT_DATA` y `confidence = null`.
- El tiempo en mercado, la duración del transporte y la temperatura medida del compartimento se listan en `factors`, pero no cambian el nivel: no existe un modelo de vida útil validado por producto.
- **No** afirma que el producto sea saludable, inocuo ni apto para consumo (`disclaimer`).

**`route`:** solo puntos GPS registrados por el transporte, nunca la ubicación del productor.
- Coordenadas redondeadas a 2 decimales (unos 1,1 km).
- Sin puntos consecutivos repetidos.
- Máximo 40 por tramo (muestra uniforme que conserva el primero y el último).
- `registeredPoints` es el total real de puntos.
- Sin transportista, placa, conductor, precisión GPS ni ids.
- `legs: []` si no hay transportes.

**`environment`:** resumen por variable, ámbito y fuente, agrupado en la base de datos (mínimo, máximo, promedio y cantidad de lecturas). No envía lecturas individuales ni la referencia del sensor. `[]` si no hay observaciones.

**Errores:** un token inexistente, revocado o mal formado responde 404 `PUBLIC_TRACEABILITY_NOT_FOUND`, sin detalles.

**Caché:**
- Respuesta HTTP con `Cache-Control: public, max-age=30`.
- El servidor guarda una caché en memoria de 30 s (`PUBLIC_TRACEABILITY_CACHE_SECONDS`) y, en cada acierto, verifica que el token siga `ACTIVE`.

**URL del QR:** `<PUBLIC_TRACEABILITY_BASE_URL>/<token>`. Para la página web pública, configurar `PUBLIC_TRACEABILITY_BASE_URL=https://<web>/traceability`. La ruta antigua `/lote/{token}` del backend redirige a `PUBLIC_TRACEABILITY_WEB_URL/<token>` si está configurada; si no, a la consulta JSON.

## 4. LotEvent

Tipos iniciales sugeridos:
- `PRODUCED`
- `HARVESTED`
- `RECEIVED`
- `TRANSFERRED`
- `DISPATCHED`
- `IN_TRANSIT`
- `DELIVERED`
- `SUBDIVIDED`
- `CONSOLIDATED`
- `CORRECTION_RECORDED`

Campos conceptuales:
- `id`
- `lotId`
- `eventType`
- `occurredAt`
- `recordedAt`
- `actorId`
- `location`
- `quantity` y `unit`, cuando aplique
- `relatedOperationId`, opcional
- `description`
- `source`

Los eventos históricos no se deben editar silenciosamente. Las correcciones deben quedar registradas como nuevos eventos o revisiones auditables.

### 4.1 Implementado en Sprint 2 (backend, 2026-11-07)

**`eventType`**: el valor se guarda como texto, sin restricción CHECK en la base de datos. Agregar un tipo solo requiere actualizar el enum del backend y este contrato.

| `eventType` | Cómo se registra |
|---|---|
| `LOT_REGISTERED` (nuevo) | Automático al crear un lote original |
| `PRODUCED`, `HARVESTED`, `RECEIVED`, `DISPATCHED`, `IN_TRANSIT`, `DELIVERED` | Usuario: `POST /api/v1/lots/{id}/events` |
| `CORRECTION_RECORDED` | Usuario: `POST /api/v1/lots/{id}/events`; requiere `correctsEventId` de un evento del mismo lote |
| `MOVED` (nuevo) | Usuario: `POST /api/v1/lots/{id}/movements` (movimiento físico de origen a destino) |
| `SUBDIVIDED` | Automático, en el lote padre, al dividir |
| `CREATED_FROM_SUBDIVISION` (nuevo) | Automático, en cada sublote, al dividir |
| `TRANSFERRED`, `CONSOLIDATED` | Reservados para sprints posteriores (se rechazan con 400) |

`MOVED` registra ubicación y custodia física; **no** cambia la propiedad comercial. La transferencia de propiedad (`TRANSFERRED`) pertenece al marketplace.

**CreateLotEventRequest** (`POST /api/v1/lots/{id}/events`):

```json
{
  "eventType": "HARVESTED",
  "occurredAt": "2026-11-02T08:00:00-05:00",
  "description": "Cosecha manual en campo",
  "location": { "description": "Fundo Las Palmas, Huaral", "latitude": -11.49, "longitude": -77.2 },
  "quantity": 1000,
  "unit": "KG",
  "actorName": "Nombre de quien registra",
  "publicVisible": true,
  "correctsEventId": null
}
```

| Campo | Obligatorio | Regla |
|---|---|---|
| `eventType` | Sí | tipo registrable por usuario (tabla anterior) |
| `occurredAt` | Sí | ISO-8601 con offset. No puede ser futuro (tolerancia de 5 min). En un sublote, no puede ser anterior a su creación |
| `description` | Sí | ≤ 500. Si `publicVisible` es true, se muestra en la ficha pública |
| `location` | No | igual que `productionLocation`; las coordenadas se envían juntas y nunca son públicas |
| `quantity` + `unit` | No | se envían juntos; `quantity` > 0 |
| `actorName` | No | ≤ 150. Dato operativo, no público (hasta que exista el módulo de participantes) |
| `publicVisible` | No | por defecto `true` |
| `correctsEventId` | Solo con `CORRECTION_RECORDED` | UUID de un evento del mismo lote |

**CreateMovementRequest** (`POST /api/v1/lots/{id}/movements`):

```json
{
  "origin": { "description": "Fundo Las Palmas, Huaral", "latitude": -11.49, "longitude": -77.2 },
  "destination": { "description": "Centro de acopio Huacho" },
  "occurredAt": "2026-11-04T10:00:00Z",
  "description": "opcional; por defecto 'Traslado de <origen> a <destino>'",
  "actorName": "opcional",
  "publicVisible": true
}
```

`origin`, `destination` y `occurredAt` son obligatorios, y el destino debe ser distinto del origen.

**LotEventResponse** (vista operativa):

```json
{
  "id": "uuid", "lotId": "uuid", "lotCode": "LOT-2026-000001",
  "eventType": "MOVED", "source": "USER",
  "occurredAt": "2026-11-04T10:00:00Z", "recordedAt": "2026-11-07T11:25:11.583Z",
  "description": "Traslado de Fundo Las Palmas, Huaral a Centro de acopio Huacho",
  "location": null,
  "fromLocation": { "description": "Fundo Las Palmas, Huaral", "latitude": null, "longitude": null },
  "toLocation": { "description": "Centro de acopio Huacho", "latitude": null, "longitude": null },
  "quantity": null, "unit": null,
  "actorName": "...", "publicVisible": true,
  "relatedLotId": null, "relatedEventId": null, "relatedOperationId": null
}
```

- `source` es `USER` o `SYSTEM`.
- `relatedLotId`: en `CREATED_FROM_SUBDIVISION`, el lote padre.
- `relatedEventId`: el evento corregido, o el `SUBDIVIDED` que originó el sublote.
- `relatedOperationId` queda reservado para las operaciones comerciales y logísticas.
- Los eventos no se editan ni se eliminan.

**Orden cronológico:** por `occurredAt`, luego por `recordedAt`. Ante un empate, el evento del ancestro va primero (orden causal).

## 4.2 Division de lotes y genealogía (Sprint 2)

**SubdivideLotRequest** (`POST /api/v1/lots/{id}/subdivisions`):

```json
{
  "parts": [
    { "quantity": 400, "unit": "KG" },
    { "quantity": 350, "unit": "KG" },
    { "quantity": 250, "unit": "KG" }
  ],
  "actorName": "opcional"
}
```

Reglas:
- De 2 a 50 partes, cada una con `quantity` > 0.
- `unit` es obligatoria y debe ser igual a la del padre (no se convierten unidades).
- La suma de las partes debe ser ≤ `availableQuantity` del padre. Si no, se responde `409 INSUFFICIENT_AVAILABLE_QUANTITY`.
- La división se registra en el instante del servidor (no admite fecha retroactiva).
- Un sublote hereda del padre `productType`, `variety`, el origen, `producerName`, `productionDate` y `harvestDate`. Además recibe su propio `id`, `code` y token/QR, con `parentLotId` = padre y `rootLotId` = lote original.
- Se puede dividir parcialmente: el remanente sigue disponible en el padre.
- Un sublote puede volver a dividirse (divisiones sucesivas).

**SubdivisionResponse** (201):

```json
{
  "subdivisionEventId": "uuid",
  "parentLot": { "...LotResponse...": "", "availableQuantity": 0 },
  "subLots": [ { "...LotResponse con publicTraceabilityUrl propio...": "" } ]
}
```

**GenealogyResponse** (`GET /api/v1/lots/{id}/genealogy`, operativa):

```json
{
  "lot":         { "id": "uuid", "code": "LOT-2026-000002", "parentLotId": "uuid", "depth": 1,
                   "quantity": 400, "availableQuantity": 400, "unit": "KG", "createdAt": "..." },
  "originalLot": { "...LotRef...": "" },
  "parentLot":   { "...LotRef o null...": "" },
  "ancestors":   [ { "...LotRef del original al padre...": "" } ],
  "children":    [ { "...LotRef de sublotes directos...": "" } ],
  "tree":        { "...GenealogyNode = LotRef + children[] recursivo, desde el lote original...": "" },
  "events":      [ { "...LotEventResponse, historial con ancestros...": "" } ]
}
```

`depth` vale 0 en el lote original, 1 en un sublote y 2 en un sublote de sublote.

## 5. ProductOffer y PurchaseRequest

Oferta:
- `id`
- `sellerParticipantId`
- `status`
- `items[]` (cada elemento referencia `lotId`, cantidad y unidad)
- `priceMode`: `FIXED`, `NEGOTIABLE`, `QUOTE_REQUESTED`
- `unitPrice`, opcional
- `currency`, opcional
- `pickupLocation`
- `availableFrom`
- `deliveryTerms`

Demanda:
- `id`
- `buyerParticipantId`
- `status`
- `productType`
- `variety`, opcional
- `requestedQuantity`
- `unit`
- `qualityRequirements`
- `deliveryLocation`
- `requiredAt`
- `targetPrice`, opcional

Una oferta no es un lote. Una oferta puede incluir uno o varios lotes; cada línea conserva su referencia de origen.

### 5.1 Implementado en Sprint 3 (backend, 2026-11-07)

Se respetan los nombres de campos del contrato. Los campos que se agregaron están marcados con (+).

**CreateProductOfferRequest** (`POST /api/v1/offers`):

```json
{
  "sellerParticipantId": "uuid",
  "actingCapability": "PRODUCER",
  "productType": "AVOCADO", "variety": "HASS",
  "quantity": 1000, "unit": "KG",
  "qualityGrade": "PRIMERA",
  "items": [ { "lotId": "uuid", "quantity": 600, "unit": "KG" },
             { "lotId": "uuid", "quantity": 400, "unit": "KG" } ],
  "priceMode": "NEGOTIABLE", "unitPrice": 5.50, "currency": "PEN",
  "pickupLocation": { "description": "Huaral, Lima", "latitude": null, "longitude": null },
  "availableFrom": "2026-11-07",
  "deliveryTerms": "Recojo en campo"
}
```

Campos agregados en el alta: `actingCapability` (+), `productType`/`variety`/`quantity`/`unit` (+, a nivel de oferta) y `qualityGrade` (+).

Reglas:
- `actingCapability` ∈ {`PRODUCER`, `INTERMEDIARY`, `COLLECTOR`, `SELLER`}, y el participante debe tenerla.
- `items` es opcional (máximo 50 líneas, sin lotes repetidos). Si se envía:
  - la suma de las líneas debe ser igual a `quantity`;
  - cada lote debe existir, estar `ACTIVE`, tener el mismo `productType` y la misma `unit`;
  - la cantidad de cada línea debe ser ≤ `availableQuantity` del lote; si no, `409 INSUFFICIENT_AVAILABLE_QUANTITY`.
- Un lote puede ser original o sublote. Su trazabilidad no cambia.
- `priceMode = FIXED` exige `unitPrice`. `QUOTE_REQUESTED` no admite `unitPrice`. Si hay `unitPrice`, `currency` es obligatoria (`PEN` | `USD`). El precio es por unidad de `unit`.

**ProductOfferResponse:** contiene los campos anteriores más `id`, `listingType` (`OFFER`), `committedQuantity` (+), `availableQuantity` (+) (= `quantity` − `committedQuantity`), `status`, `createdAt`, `updatedAt` y `closedAt`. Cada item incluye `lotCode` (+), `rootLotId` (+) y `committedQuantity` (+).

**CreatePurchaseRequestRequest** (`POST /api/v1/purchase-requests`):

```json
{
  "buyerParticipantId": "uuid",
  "actingCapability": "BUYER",
  "productType": "AVOCADO", "variety": "HASS",
  "requestedQuantity": 800, "unit": "KG",
  "qualityRequirements": "Calibre 18-22",
  "deliveryLocation": { "description": "Mercado Mayorista de Lima" },
  "requiredAt": "2026-11-17",
  "targetPrice": 5.00, "currency": "PEN",
  "terms": "opcional"
}
```

Reglas:
- `actingCapability` ∈ {`INTERMEDIARY`, `COLLECTOR`, `BUYER`}.
- `requiredAt` es una **fecha** (`YYYY-MM-DD`, hora de Perú) y no puede ser pasada.
- Si se envía `targetPrice`, `currency` es obligatoria.

La respuesta (`PurchaseRequestResponse`) agrega `id`, `listingType` (`PURCHASE_REQUEST`), `committedQuantity`, `availableQuantity`, `status` y las fechas.

**`status` de una publicación (`ListingStatus`):**
- `ACTIVE` pasa a `FULLY_COMMITTED` cuando toda la cantidad queda comprometida en acuerdos. Si se cancela un acuerdo, vuelve a `ACTIVE`.
- `ACTIVE`/`FULLY_COMMITTED` pasa a `CLOSED` cuando quien publicó la cierra. `CLOSED` es terminal: las negociaciones abiertas se cancelan y los acuerdos ya celebrados se mantienen.

**ProductListingSummary** (búsqueda combinada `GET /api/v1/product-listings`): `id`, `listingType`, `participantId`, `actingCapability`, `productType`, `variety`, `quantity`, `availableQuantity`, `unit`, `quality`, `locationDescription`, `availableFrom`, `requiredAt`, `priceMode`, `price`, `currency`, `lotCount`, `status`, `createdAt`.

## 8. Participant (Sprint 3)

```json
{ "displayName": "Asociación de Productores de Huaral", "participantType": "PRODUCER", "capabilities": ["BUYER"] }
```

Respuesta: `{ "id", "displayName", "participantType", "capabilities": [...], "status": "ACTIVE", "registeredAt" }`.

- `participantType` es `PRODUCER` | `INTERMEDIARY` | `CARRIER` (productor, intermediario, transportista).
- `capabilities` ∈ {`PRODUCER`, `INTERMEDIARY`, `COLLECTOR` (acopiador), `BUYER`, `SELLER`, `CARRIER`}. Lo que se envía **se suma** a las capacidades por defecto del tipo:

| Tipo | Capacidades por defecto |
|---|---|
| `PRODUCER` | `PRODUCER`, `SELLER` |
| `INTERMEDIARY` | `INTERMEDIARY`, `COLLECTOR`, `BUYER`, `SELLER` |
| `CARRIER` | `CARRIER` |

  Un transportista puede, por ejemplo, agregar `BUYER`/`SELLER` para comerciar.
- `status` es `ACTIVE` | `INACTIVE`. Un participante inactivo no publica ni negocia (`409 PARTICIPANT_NOT_ACTIVE`); el cambio de estado no está expuesto todavía.
- No se guardan contactos ni documentos de identidad. Tampoco hay autenticación: cada operación declara su `participantId` y su `actingCapability`, y el backend valida que el participante exista, esté activo y tenga esa capacidad.

## 9. Marketplace de transporte (Sprint 3)

**CreateTransportOfferRequest** (`POST /api/v1/transport-offers`):

```json
{
  "carrierParticipantId": "uuid",
  "vehicleType": "REFRIGERATED_TRUCK",
  "capacityQuantity": 5000, "capacityUnit": "KG",
  "operatingZone": { "description": "Lima Norte" },
  "routesDescription": "Huaral - Lima - Callao",
  "availableFrom": "2026-11-07", "availableUntil": "2026-12-07",
  "refrigerated": true,
  "priceMode": "NEGOTIABLE", "rate": 800, "pricingBasis": "FLAT", "currency": "PEN",
  "terms": "opcional"
}
```

- El participante necesita la capacidad `CARRIER`.
- `vehicleType` es un código en mayúsculas.
- Si se indica `rate`, `currency` y `pricingBasis` son obligatorios.
- `availableUntil` ≥ `availableFrom` y no puede ser una fecha pasada.
- La oferta **no descuenta capacidad** (la disponibilidad es temporal) y puede originar varios acuerdos.

**CreateTransportRequestRequest** (`POST /api/v1/transport-requests`):

```json
{
  "requesterParticipantId": "uuid", "actingCapability": "BUYER",
  "cargoDescription": "Palta Hass 700 kg en jabas", "productType": "AVOCADO",
  "quantity": 700, "unit": "KG",
  "pickupLocation": { "description": "Huaral, Lima" },
  "deliveryLocation": { "description": "Mercado Mayorista de Lima" },
  "requiredDate": "2026-11-10",
  "refrigerationRequired": false,
  "specialRequirements": "No apilar más de 8 jabas",
  "targetPrice": null, "pricingBasis": null, "currency": null,
  "relatedCommercialAgreementId": "uuid opcional"
}
```

- Cualquier capacidad puede solicitar transporte.
- El destino debe ser distinto del recojo, y `requiredDate` no puede ser pasada.
- Si se envía `relatedCommercialAgreementId`, el acuerdo debe existir y el solicitante debe ser parte de él.
- Cuando se acepta un servicio, la solicitud pasa a `FULLY_COMMITTED`.

**`pricingBasis`:** `PER_UNIT` (importe = cantidad × precio) | `FLAT` (importe = precio, p. ej. por viaje).

Respuestas: `TransportOfferResponse`, `TransportRequestResponse` (los campos anteriores más `id`, `listingType`, `status` y fechas) y `TransportListingSummary` (búsqueda).

## 10. Negociaciones y acuerdos (Sprint 3)

**Apertura (cotización)**

`POST /api/v1/product-listings/{id}/negotiations`:

```json
{ "participantId": "uuid", "actingCapability": "BUYER", "quantity": 700, "unit": "KG",
  "unitPrice": 5.00, "currency": "PEN", "message": "Pago a 15 días", "expiresAt": "2026-11-08T23:00:00-05:00" }
```

Capacidades permitidas para quien inicia:
- sobre una `OFFER` (lado comprador): {`INTERMEDIARY`, `COLLECTOR`, `BUYER`};
- sobre una `PURCHASE_REQUEST` (lado vendedor): {`PRODUCER`, `INTERMEDIARY`, `COLLECTOR`, `SELLER`}.

El precio de productos es siempre `PER_UNIT`.

`POST /api/v1/transport-listings/{id}/negotiations`: igual, más `pricingBasis` (obligatorio).
- Sobre una `TRANSPORT_OFFER`, quien contrata puede tener cualquier capacidad y debe enviar `cargoDescription`, `pickupLocationDescription`, `deliveryLocationDescription` y `serviceDate` (dentro de la disponibilidad del transportista).
- Sobre una `TRANSPORT_REQUEST`, solo puede iniciar `CARRIER`, y los detalles se toman de la solicitud.

**Contraoferta** (`POST /api/v1/negotiations/{id}/counteroffers`): `{ "participantId", "quantity"?, "unit"?, "unitPrice"?, "pricingBasis"?, "currency"?, "message"?, "expiresAt"? }`. Los campos omitidos conservan el valor de la propuesta anterior.

**Aceptar, rechazar y cancelar** (`POST /api/v1/negotiations/{id}/accept|reject|cancel`): `{ "participantId": "uuid", "reason": "opcional" }`.

**Reglas de cada propuesta:**
- `unit` es la de la publicación.
- La cantidad debe ser ≤ disponible de la publicación (productos) o ≤ capacidad o carga (transporte). Si no, `409 INSUFFICIENT_AVAILABLE_QUANTITY`.
- Con precio `FIXED`, el precio, la moneda (y la base, en transporte) deben ser los publicados. Solo se negocia la cantidad.
- `expiresAt`, si se envía, debe ser futuro.
- Nadie puede negociar sobre su propia publicación.

**Estados y transiciones (`NegotiationStatus`):**

```text
cotización                    -> PENDING
PENDING | COUNTEROFFERED      --contraoferta-->             COUNTEROFFERED
PENDING | COUNTEROFFERED      --aceptar-->                  ACCEPTED   (crea el acuerdo)
PENDING | COUNTEROFFERED      --rechazar-->                 REJECTED
PENDING | COUNTEROFFERED      --cancelar / cierre-->        CANCELLED
PENDING | COUNTEROFFERED      --vence última propuesta-->   EXPIRED
```

Reglas de las transiciones:
- `ACCEPTED`, `REJECTED`, `CANCELLED` y `EXPIRED` son terminales: cualquier acción posterior devuelve `409 NEGOTIATION_CLOSED`.
- **Turnos:** solo la parte que **no** hizo la última propuesta puede contraofertar, aceptar o rechazar (`409 NOT_YOUR_TURN`). Cancelar lo puede hacer cualquiera de las partes.
- Quien no es parte recibe `403 NOT_NEGOTIATION_PARTY`.
- **Vencimiento:** se aplica en la siguiente acción, que persiste `EXPIRED` y responde `409 NEGOTIATION_EXPIRED`. Mientras tanto, la consulta muestra `effectiveStatus = EXPIRED`.

**NegotiationResponse:**

```json
{
  "id": "uuid", "market": "PRODUCT", "listingId": "uuid",
  "requester": { "participantId": "uuid", "capability": "BUYER" },
  "recipient": { "participantId": "uuid", "capability": "PRODUCER" },
  "status": "COUNTEROFFERED", "effectiveStatus": "COUNTEROFFERED",
  "awaitingResponseFrom": "uuid",
  "transportDetails": null,
  "proposals": [
    { "id": "uuid", "sequenceNumber": 1, "proposedByParticipantId": "uuid", "quantity": 700, "unit": "KG",
      "unitPrice": 5.0, "pricingBasis": "PER_UNIT", "currency": "PEN", "totalAmount": 3500.00,
      "message": "Pago a 15 días", "expiresAt": null, "createdAt": "..." },
    { "sequenceNumber": 2, "unitPrice": 5.3, "totalAmount": 3710.00, "...": "" }
  ],
  "acceptedProposalId": null, "commercialAgreementId": null, "logisticsAgreementId": null,
  "closeReason": null, "createdAt": "...", "updatedAt": "...", "closedAt": null
}
```

Las propuestas son **inmutables**: el historial nunca se sobrescribe.

**Aceptación** (`200 AcceptanceResponse`): `{ "negotiation": NegotiationResponse, "commercialAgreement": CommercialAgreementResponse | null, "logisticsAgreement": LogisticsAgreementResponse | null }`.

**CommercialAgreementResponse:**

```json
{
  "id": "uuid", "negotiationId": "uuid", "listingId": "uuid", "listingType": "OFFER",
  "seller": { "participantId": "uuid", "capability": "PRODUCER" },
  "buyer":  { "participantId": "uuid", "capability": "BUYER" },
  "productType": "AVOCADO", "variety": "HASS",
  "quantity": 700, "unit": "KG", "unitPrice": 5.3, "currency": "PEN", "totalAmount": 3710.00,
  "terms": "Precio por calidad PRIMERA",
  "lots": [ { "lotId": "uuid", "lotCode": "LOT-2026-000008", "rootLotId": "uuid", "quantity": 600, "unit": "KG" },
            { "lotId": "uuid", "lotCode": "LOT-2026-000009", "rootLotId": "uuid", "quantity": 100, "unit": "KG" } ],
  "status": "ACTIVE", "acceptedAt": "...", "cancelledAt": null, "cancelReason": null
}
```

- En una `OFFER`, el vendedor es quien publicó. En una `PURCHASE_REQUEST`, el comprador es quien publicó.
- `terms` es el mensaje de la propuesta aceptada.
- `lots` indica cuánto se comprometió de cada lote: se asigna en el orden de los items, sin superar lo ofrecido de cada línea ni el disponible real del lote. En una demanda, `lots` va vacío (todavía no se vinculan lotes).
- **No hay pagos ni comisiones:** el importe es informativo.

**Reserva de cantidades:**
- Al aceptar, en una sola transacción, se bloquean la publicación y los lotes (en orden de UUID). Luego se compromete la cantidad: `listing.committedQuantity += q`; `lot.availableQuantity -= q` y `lot.committedQuantity += q`.
- Se registra un evento **privado** `SALE_AGREED` en cada lote, con `relatedOperationId` = id del acuerdo y `publicVisible = false`.
- Si algo falla, no cambia nada y la negociación sigue abierta.
- Como la división (Sprint 2) descuenta del mismo `availableQuantity` con el mismo bloqueo, una cantidad no puede venderse y dividirse a la vez.

**Cancelar un acuerdo** (`POST /api/v1/commercial-agreements/{id}/cancel`, cualquiera de las partes): solo un acuerdo `ACTIVE`. Libera la cantidad en la publicación y en los lotes y registra `SALE_AGREEMENT_CANCELLED` (privado). Estados del acuerdo: `ACTIVE` → `CANCELLED`.

**LogisticsAgreementResponse:**

```json
{
  "id": "uuid", "negotiationId": "uuid", "transportListingId": "uuid", "listingType": "TRANSPORT_REQUEST",
  "carrier": { "participantId": "uuid", "capability": "CARRIER" },
  "shipper": { "participantId": "uuid", "capability": "BUYER" },
  "cargoDescription": "Palta Hass 700 kg en jabas", "quantity": 700, "unit": "KG",
  "pickupLocationDescription": "Huaral, Lima", "deliveryLocationDescription": "Mercado Mayorista de Lima",
  "serviceDate": "2026-11-10", "refrigerationRequired": false,
  "unitPrice": 750, "pricingBasis": "FLAT", "currency": "PEN", "totalAmount": 750.00,
  "terms": null, "relatedCommercialAgreementId": "uuid",
  "status": "ACTIVE", "acceptedAt": "...", "cancelledAt": null, "cancelReason": null
}
```

- El acuerdo logístico es **distinto** del comercial: no transfiere propiedad ni modifica cantidades comerciales ni eventos de lote.
- Si se cancela (`POST /api/v1/logistics-agreements/{id}/cancel`), una solicitud atendida vuelve a `ACTIVE`.
- La ejecución (recojo, tránsito, entrega, GPS) corresponde al Sprint 4.

**Nuevos `eventType` (§4.1):** `SALE_AGREED` y `SALE_AGREEMENT_CANCELLED` (SYSTEM, privados). Una operación comercial **no** es un movimiento físico (`MOVED`).

**Campo nuevo en `LotResponse`/`LotSummaryResponse`:** `committedQuantity`. La cantidad asignada a sublotes es `quantity` − `availableQuantity` − `committedQuantity`.

## 6. TransportOperation y TrackingPoint

`TransportOperation`:
- `id`
- `status`
- `carrierParticipantId`
- `origin`
- `destination`
- `plannedPickupAt`
- `plannedDeliveryAt`
- `trackingIntervalMinutes`
- `relatedCommercialAgreementId`, opcional

`TrackingPoint`:
- `id`
- `transportOperationId`
- `capturedAt`
- `receivedAt`
- `latitude`
- `longitude`
- `gpsAccuracyMeters`
- `speed`, opcional
- `ambientTemperatureC`, opcional
- `ambientHumidityPercent`, opcional
- `environmentalSource`, opcional
- `deviceReference`, opcional

`capturedAt` es el instante de captura en el dispositivo; `receivedAt` es el instante de recepción en el servidor. No confundir temperatura ambiental estimada con temperatura del producto.

### 6.1 TransportOperation — implementado en Sprint 4 (backend, 2026-11-07)

Se respetan los nombres de §6. Lo agregado se marca con (+).

**Crear:** `POST /api/v1/logistics-agreements/{id}/transport-operations`, solo por el transportista del acuerdo:

```json
{ "participantId": "uuid", "trackingIntervalMinutes": 15,
  "plannedPickupAt": "2026-11-08T07:00:00-05:00", "plannedDeliveryAt": "2026-11-08T12:00:00-05:00" }
```

- El acuerdo logístico debe estar `ACTIVE`, y solo puede tener una operación no cancelada.
- `trackingIntervalMinutes` va de 10 a 360 (por defecto 30). Es la frecuencia de captura sugerida al móvil; el backend no la impone.
- `origin`, `destination`, la carga y `quantity`/`unit` se copian del acuerdo logístico.
- Si el acuerdo está vinculado a un acuerdo comercial, los lotes se **precargan** desde las asignaciones de ese acuerdo.

**TransportOperationResponse:**

```json
{
  "id": "uuid", "logisticsAgreementId": "uuid", "relatedCommercialAgreementId": "uuid",
  "carrierParticipantId": "uuid", "shipperParticipantId": "uuid",
  "status": "IN_TRANSIT", "allowedActions": ["REPORT_TRACKING", "REPORT_OBSERVATION", "ARRIVE"],
  "cargoDescription": "Palta Hass 900 kg", "quantity": 900, "unit": "KG",
  "origin": "Huaral, Lima", "destination": "Mercado Mayorista de Lima",
  "plannedPickupAt": null, "plannedDeliveryAt": null, "trackingIntervalMinutes": 15,
  "vehicle": { "plate": "ABC-123", "vehicleType": "REFRIGERATED_TRUCK", "description": "Furgón refrigerado 5 t" },
  "driverName": "opcional",
  "lots": [
    { "lotId": "uuid", "lotCode": "LOT-2026-000020", "parentLotId": "uuid", "rootLotId": "uuid",
      "rootLotCode": "LOT-2026-000019", "subLot": true, "quantity": 600, "unit": "KG" },
    { "lotId": "uuid", "lotCode": "LOT-2026-000022", "parentLotId": null, "rootLotId": "uuid",
      "rootLotCode": "LOT-2026-000022", "subLot": false, "quantity": 300, "unit": "KG" }
  ],
  "assignedAt": "...", "readyAt": "...", "startedAt": "...", "arrivedAt": null, "deliveredAt": null,
  "completedAt": null, "cancelledAt": null, "cancelReason": null, "createdAt": "...", "updatedAt": "..."
}
```

Los campos agregados son: `allowedActions` (+), `vehicle` (+), `driverName` (+), `lots` (+) y los hitos (+).

**Estados (`TransportOperationStatus`) y acciones:**

| Acción | Endpoint (`/api/v1/transport-operations/{id}/...`) | Desde → hasta | Quién | Evento de trazabilidad por lote |
|---|---|---|---|---|
| Asignar vehículo | `assign` | `PENDING` → `ASSIGNED` (también reasigna en `ASSIGNED`/`READY`) | transportista | — |
| Preparar | `prepare` | `ASSIGNED`/`READY` → `READY` | transportista | — |
| Iniciar | `start` | `READY` → `IN_TRANSIT` | transportista | `DISPATCHED` (público) |
| Llegada | `arrive` | `IN_TRANSIT` → `ARRIVED` | transportista | `MOVED` origen → destino (público) |
| Confirmar entrega | `delivery` | `ARRIVED` → `DELIVERED` | receptor | `DELIVERED` (público); `DELIVERY_REJECTED` (privado) si falta cantidad |
| Finalizar | `complete` | `DELIVERED` → `COMPLETED` | transportista | — |
| Cancelar | `cancel` | `PENDING`/`ASSIGNED`/`READY` → `CANCELLED` | transportista o contratante | — (no hubo movimiento) |

- Una transición inválida devuelve `409 INVALID_TRANSPORT_TRANSITION`. `COMPLETED` y `CANCELLED` son terminales. Un transporte iniciado **no se cancela** en V1.
- Los eventos del transporte llevan `relatedOperationId` = id de la operación y `source = SYSTEM`. Las descripciones públicas no incluyen placa, conductor, coordenadas ni datos comerciales.

**Cuerpos de las acciones:**
- `assign`: `{ "participantId", "vehicle": { "plate": "ABC-123", "vehicleType": "REFRIGERATED_TRUCK", "description"? }, "driverName"? }`. La placa sigue `^[A-Z0-9-]{5,10}$`.
- `prepare`: `{ "participantId", "lots"?: [ { "lotId", "quantity", "unit" } ] }`. Si se omite `lots`, se conserva la carga precargada. Para pasar a `READY` se necesita al menos un lote.
- `start`, `arrive` y `complete`: `{ "participantId", "occurredAt"? }`.
  - `occurredAt` es opcional (por defecto, ahora), lo que permite registrar un hito con retraso.
  - No puede ser futuro (tolerancia de 5 min).
  - Debe ser ≥ el hito previo: `start` ≥ `readyAt`, `arrive` ≥ `startedAt`, `complete` ≥ `deliveredAt`.
- `cancel`: `{ "participantId", "reason"? }`.

**Reglas de la carga (`lots`):**
- La unidad es la del acuerdo, la suma debe ser ≤ `quantity` del acuerdo, sin lotes repetidos y con lotes `ACTIVE`.
- Por cada lote: cantidad ≤ base − lo asignado a otras operaciones en curso (`PENDING`…`ARRIVED`). Si no, `409 INSUFFICIENT_AVAILABLE_QUANTITY`. Los lotes se bloquean en orden de UUID.
  - Con acuerdo comercial vinculado, la base es lo comprometido de ese lote en el acuerdo, y el lote debe pertenecer a él.
  - Sin vínculo, la base es la cantidad física del lote (`availableQuantity` + `committedQuantity`).
- Se conserva `lotId`, `parentLotId`, `rootLotId` y `rootLotCode` (genealogía del Sprint 2).

**Sin efectos comerciales:** la operación no modifica acuerdos comerciales, `committedQuantity` ni la propiedad de la mercancía. No se genera `TRANSFERRED`.

**Integración con el Sprint 3:**
- Cancelar un acuerdo logístico cuyo transporte ya inició responde `409 TRANSPORT_ALREADY_STARTED`.
- Si el transporte aún no inició, la operación se cancela junto con el acuerdo.

### 6.2 TrackingPoint — implementado en Sprint 4

**Cambio respecto al contrato inicial:** `ambientTemperatureC`, `ambientHumidityPercent` y `environmentalSource` **salen de TrackingPoint** y pasan a `EnvironmentalObservation` (§6.3). Así se identifica la fuente y el ámbito de cada dato y no se mezcla posición con ambiente. Ningún cliente los consumía todavía. Se agregan `clientPointId` (+) y `source` (+).

**Registrar:** `POST /api/v1/transport-operations/{id}/tracking-points`. Admite de 1 a 500 puntos, **en cualquier orden** (sincronización offline):

```json
{ "points": [
  { "clientPointId": "uuid generado en el móvil", "latitude": -11.40, "longitude": -77.15,
    "capturedAt": "2026-11-07T12:30:19.43Z", "gpsAccuracyMeters": 12, "speed": 15.0,
    "source": "DEVICE_GPS", "deviceReference": "android-01" }
] }
```

**Respuesta (200, `BatchResult`):** `{ "received": 6, "accepted": 4, "duplicates": 1, "rejected": [ { "index": 5, "clientId": null, "field": "latitude", "message": "obligatoria, entre -90 y 90" } ] }`.

- Cada punto se valida **por separado**: los válidos se guardan aunque otros se rechacen.
- Un `clientPointId` ya recibido (o repetido en el lote) se cuenta como duplicado y no se guarda dos veces. Por eso el móvil puede **reenviar el mismo lote sin riesgo**.

**Reglas de cada punto:**
- `latitude` ∈ [-90, 90] y `longitude` ∈ [-180, 180], obligatorias.
- `capturedAt` es obligatorio, en ISO-8601 con offset, y no puede ser futuro (5 min de tolerancia).
- `capturedAt` debe estar entre `startedAt` y `arrivedAt` de la operación.
- `source` ∈ {`DEVICE_GPS`, `DEVICE_NETWORK`, `MANUAL_ENTRY`}. `gpsAccuracyMeters` es obligatorio salvo en `MANUAL_ENTRY` y va de 0 a 100 000.
- `speed` va en **m/s** (0 a 100).
- `receivedAt` lo asigna el servidor.

**Estado de la operación:**
- Se aceptan puntos en `IN_TRANSIT`, `ARRIVED`, `DELIVERED` y `COMPLETED`; en los tres últimos, solo puntos capturados durante el viaje y sincronizados tarde.
- En otros estados se responde `409 TRACKING_NOT_ACTIVE`.

**Consultas:**
- `GET .../tracking-points?from=&to=&page=&size=` (size por defecto 100): ordena por `capturedAt` y filtra el intervalo [from, to] sobre `capturedAt`.
- `GET .../tracking-points/latest`: última posición **por instante de captura**, no por orden de llegada. Responde `404 TRACKING_POINT_NOT_FOUND` si no hay puntos.

Respuesta de cada punto: `{ id, transportOperationId, clientPointId, latitude, longitude, capturedAt, receivedAt, gpsAccuracyMeters, speed, source, deviceReference }`.

**Lo que NO hacen los puntos GPS:** no son eventos de trazabilidad, no modifican lotes, cantidades ni acuerdos, y **no se exponen en la ficha pública**.

### 6.3 EnvironmentalObservation — implementado en Sprint 4

**Registrar:** `POST /api/v1/transport-operations/{id}/environmental-observations`. Admite de 1 a 500 observaciones, con la misma semántica por lotes, idempotente con `clientObservationId`:

```json
{ "observations": [
  { "clientObservationId": "uuid", "variable": "AIR_TEMPERATURE", "value": 6.5, "unit": "CELSIUS",
    "scope": "CARGO_COMPARTMENT", "sourceType": "PHYSICAL_SENSOR", "sensorReference": "LOGGER-01",
    "capturedAt": "2026-11-07T12:30:19Z" },
  { "variable": "AIR_TEMPERATURE", "value": 24, "unit": "CELSIUS", "scope": "OUTDOOR_AMBIENT",
    "sourceType": "WEATHER_ESTIMATE", "provider": "Servicio meteorológico (estimado)",
    "capturedAt": "2026-11-07T12:30:19Z", "latitude": -11.4, "longitude": -77.15 }
] }
```

**Valores y reglas:**
- **`variable` → `unit`:** `AIR_TEMPERATURE` → `CELSIUS` [-50, 70]; `RELATIVE_HUMIDITY` → `PERCENT` [0, 100]. El valor admite como máximo 2 decimales.
- **`sourceType`:**
  - `PHYSICAL_SENSOR`: requiere `sensorReference`.
  - `MANUAL_READING`: lectura con un instrumento; `sensorReference` opcional.
  - `WEATHER_ESTIMATE`: requiere `provider`, solo admite `scope = OUTDOOR_AMBIENT` y no admite `sensorReference`.
  - **No existe una fuente "teléfono":** la temperatura del celular no se acepta.
- **`scope`:** `OUTDOOR_AMBIENT` (ambiente exterior) | `CARGO_COMPARTMENT` (aire del compartimento; solo con datos medidos). **No hay ámbito "interior del producto"**: ninguna observación representa la temperatura interna de la mercancía ni permite afirmar inocuidad.
- **Ubicación:** `latitude`/`longitude` son opcionales y van juntas.
- **Ventana:** `capturedAt` debe estar entre `startedAt` y `deliveredAt` (incluye la recepción). Se aceptan observaciones en los mismos estados que los puntos GPS; en otros, `409 OBSERVATIONS_NOT_ACTIVE`.

**Consulta:** `GET .../environmental-observations?variable=&sourceType=&scope=&from=&to=&page=&size=`. Cada observación incluye `measured` (true = sensor o lectura manual; false = estimación) e `interpretation`, un texto para mostrar junto al valor que siempre aclara que no es la temperatura interna del producto. No se exponen en la ficha pública.

### 6.4 Delivery (entrega) — implementado en Sprint 4

**Confirmar:** `POST /api/v1/transport-operations/{id}/delivery` (201). Solo en `ARRIVED`; hay una sola entrega por operación:

```json
{ "receiverParticipantId": "uuid", "actingCapability": "BUYER", "deliveredAt": "opcional",
  "receptionStatus": "PARTIAL",
  "lots": [ { "lotId": "uuid", "deliveredQuantity": 580 }, { "lotId": "uuid", "deliveredQuantity": 300 } ],
  "observations": "20 kg con daño mecánico" }
```

- **Receptor:** quien contrató el transporte, o el comprador del acuerdo comercial vinculado. Si no, `403 NOT_AUTHORIZED_RECEIVER`. Debe tener la capacidad declarada.
- **Lotes:** cada lote debe pertenecer a la carga, y `deliveredQuantity` va de 0 a lo transportado. Si supera lo transportado, `400`, y además hay un CHECK en la BD. Un lote omitido cuenta como entregado = 0.
- **`receptionStatus`:**
  - `ACCEPTED`: se entregó todo.
  - `ACCEPTED_WITH_OBSERVATIONS`: se entregó todo, con observaciones.
  - `PARTIAL`: 0 < entregado < transportado.
  - `REJECTED`: entregado = 0.
  - Fuera de `ACCEPTED`, `observations` es obligatoria.
- **`deliveredAt`:** opcional (por defecto, ahora); debe ser ≥ `arrivedAt` y no futuro.

**Respuesta (`DeliveryResponse`):** `{ id, transportOperationId, receiver: { participantId, capability }, deliveredAt, recordedAt, receptionStatus, observations, lots: [ { lotId, lotCode, rootLotId, transportedQuantity, deliveredQuantity, rejectedQuantity, unit } ] }`. Se consulta con `GET .../delivery`.

**Eventos generados:**
- `DELIVERED` (público) con la cantidad entregada de cada lote;
- `DELIVERY_REJECTED` (privado) con la cantidad no recibida.

La entrega **no transfiere propiedad** ni cambia el estado del acuerdo comercial. La transferencia y el cierre comercial quedan para un sprint posterior.

**Nuevo `eventType` (§4.1):** `DELIVERY_REJECTED` (SYSTEM, privado). Además, `DISPATCHED`, `MOVED` y `DELIVERED` ahora también los genera el backend como hitos del transporte.

## 11. Cuentas y autenticación (Sprint 5, ADR-042)

**LoginRequest:** `{ "username": "productor.huaral", "password": "..." }`. El usuario no distingue mayúsculas.

**LoginResponse:** `{ "accessToken": "<JWT>", "tokenType": "Bearer", "expiresAt": "2026-11-09T21:00:00Z", "user": UserResponse }`.

**UserResponse** (nunca incluye la contraseña ni su hash):

```json
{ "id": "uuid", "username": "productor.huaral", "role": "OPERATOR", "participantId": "uuid",
  "participantDisplayName": "Productores Huaral", "status": "ACTIVE", "createdAt": "...", "lastLoginAt": "..." }
```

**CreateUserRequest** (ADMIN): `{ "username", "password", "role", "participantId"? }`.
- `username`: `^[a-zA-Z0-9._-]{3,60}$`, único; se guarda en minúsculas.
- `password`: de 8 a 200 caracteres; se guarda con BCrypt.
- `role`: `ADMIN` (administra la plataforma; no opera en el marketplace), `REGULATOR` (solo reportes agregados) u `OPERATOR` (actúa como un participante).
- `participantId`: obligatorio solo con `OPERATOR` y prohibido con los otros roles. Un participante puede tener varias cuentas, por ejemplo una por empleado.
- El primer administrador se crea al arrancar con `BOOTSTRAP_ADMIN_USERNAME` y `BOOTSTRAP_ADMIN_PASSWORD`.

**`LotResponse` (aditivo):** `registeredByParticipantId`, el participante autenticado que registró el lote (`null` en lotes anteriores al Sprint 5). No se publica en la ficha pública.

## 12. ReportSummary (Sprint 5, ADR-043)

`GET /api/v1/reports/summary?from=&to=` (ISO-8601 con offset; intervalo `[from, to)` sobre la fecha de registro de cada entidad). Solo conteos y sumas; **no** contiene nombres, identificadores, precios, placas, coordenadas ni contactos.

```json
{
  "generatedAt": "...", "from": null, "to": null,
  "lots": { "originalLots": 61, "subLots": 54,
            "byProduct": [ { "productType": "AVOCADO", "unit": "KG", "originalLots": 54, "subLots": 54, "registeredQuantity": 49000 } ] },
  "marketplace": {
    "productListings":   [ { "group": "OFFER", "status": "ACTIVE", "count": 5 } ],
    "transportListings": [ { "group": "TRANSPORT_REQUEST", "status": "FULLY_COMMITTED", "count": 4 } ],
    "negotiations":      [ { "group": "PRODUCT", "status": "ACCEPTED", "count": 22 } ],
    "commercialAgreementsByStatus": { "ACTIVE": 22 },
    "agreedQuantityByUnit": [ { "unit": "KG", "quantity": 18400 } ],
    "logisticsAgreementsByStatus": { "ACTIVE": 20 } },
  "transport": {
    "operationsByStatus": { "COMPLETED": 12, "ARRIVED": 2 },
    "deliveriesByReceptionStatus": { "PARTIAL": 10, "ACCEPTED": 2 },
    "deliveredByUnit": [ { "unit": "KG", "transported": 10800, "delivered": 10610, "notReceived": 190 } ],
    "tracking": { "points": 120, "averageAccuracyMeters": 20.9, "operationsWithPoints": 15 },
    "observationsBySource": { "PHYSICAL_SENSOR": 14, "WEATHER_ESTIMATE": 2 } },
  "monthly": [ { "month": "2026-11", "originalLots": 61, "transportsStarted": 14, "transportsCompleted": 12, "commercialAgreements": 22 } ]
}
```

- `registeredQuantity` suma solo lotes originales (los sublotes están contenidos en ellos) y no convierte unidades.
- `monthly` usa meses en hora de Lima.

## 13. Auto-registro y perfil privado (Sprint 6, ADR-044)

**RegisterRequest** (`POST /api/v1/auth/register`, público). Respuesta: `201 LoginResponse` (§11), con la sesión ya iniciada.

```json
{ "role": "PRODUCER", "displayName": "Fundo Lurín", "email": "productor@ejemplo.pe", "password": "...",
  "profile": ProfileFields }
```

- `role`: `PRODUCER` | `CARRIER` | `COLLECTOR` (acopiador). Crea un participante de tipo `PRODUCER`, `CARRIER` o `INTERMEDIARY`, con las capacidades por defecto del tipo (§8).
- Crea una cuenta `OPERATOR` cuyo `username` es el `email` en minúsculas (máximo 120 caracteres). El login (§11) acepta el correo o el usuario. `LoginRequest.username` pasa de 60 a 120 caracteres como máximo.
- `password`: de 8 a 200 caracteres. La confirmación de la contraseña se valida solo en el cliente.
- Si el correo ya está registrado, responde `409 EMAIL_TAKEN`.
- La cuenta queda `ACTIVE`. El administrador puede deshabilitarla con `POST /users/{id}/status`.

**ProfileFields:**

```json
{ "documentType": "DNI", "documentNumber": "45678912", "phone": "+51 987654321",
  "location": { "description": "Lurín, Lima", "latitude": -12.27, "longitude": -76.87 },
  "operationZone": "Valle de Lurín", "businessType": "Pequeño productor", "mainProducts": ["BANANA", "AVOCADO"],
  "vehicleType": null, "vehicleCapacity": null, "vehicleCapacityUnit": null, "vehicleDetails": null,
  "commercialInfo": null }
```

| Campo | Regla |
|---|---|
| `documentType` | `DNI` (8 dígitos) \| `RUC` (11 dígitos) \| `CE` (de 9 a 12 caracteres alfanuméricos) |
| `phone` | `^\+?[0-9 ]{7,20}$` |
| `location` | `description` obligatoria; `latitude` y `longitude` se envían juntas o no se envían |
| `PRODUCER` | `operationZone` (zona de producción) y al menos un elemento en `mainProducts` |
| `CARRIER` | `operationZone`, `vehicleType`, `vehicleCapacity` > 0 y `vehicleCapacityUnit` (unidad §7) |
| `COLLECTOR` | `businessType` y al menos un elemento en `mainProducts` (productos que compra) |

`mainProducts` admite como máximo 20 elementos de hasta 50 caracteres; la app envía códigos de producto. Los errores usan `400 VALIDATION_ERROR`, con `details[].field` = `profile.<campo>`.

**Perfil propio:** `GET /api/v1/profile` y `PUT /api/v1/profile` (solo `OPERATOR`; otro rol recibe `403 PROFILE_REQUIRES_OPERATOR`).

```json
{ "participantId": "uuid", "displayName": "Fundo Lurín", "participantType": "PRODUCER", "capabilities": ["PRODUCER", "SELLER"],
  "username": "productor@ejemplo.pe", "registrationRole": "PRODUCER", "email": "productor@ejemplo.pe",
  "profile": ProfileFields, "reputation": null, "updatedAt": "..." }
```

- **`UpdateProfileRequest`:** `{ "displayName", "email"?, "profile": ProfileFields }`.
  - El rol no se edita.
  - `email` solo se usa si el participante aún no tiene perfil (lo creó el administrador). En un perfil existente el correo es el usuario y no cambia.
- **Respuesta del perfil:**
  - `profile` es `null` en participantes creados por el administrador que aún no completaron sus datos.
  - `reputation` es siempre `null`: el backend todavía no calcula reputación. Los clientes muestran "Sin calificaciones" y no inventan un valor.
- **Privacidad:** documento, teléfono, correo y coordenadas del perfil **no** se incluyen en `ParticipantResponse` (§8), ni en búsquedas o reportes, ni en la ficha pública. Solo los lee el propio participante.
- **Lo que no está en el contrato y no se simula:**
  - fotos de perfil y de productos (no hay almacenamiento de archivos);
  - horario de recepción y "¿necesita transporte?" de una necesidad: la app los envía como texto en `terms` (§5.1);
  - vehículos como entidad propia: el vehículo del transportista vive en el perfil y la asignación por operación sigue siendo la del §6.1.

## 14. Mapa del mercado (Sprint 7, ADR-047)

**Coordenadas en las búsquedas (aditivo):** `ProductListingSummary` y `TransportListingSummary` agregan `latitude` y `longitude` (`null` si no se registraron). En un producto son las de `pickupLocation`; en una demanda, las de `deliveryLocation`; en transporte, las del origen (recojo o zona). Estos campos ya eran visibles en el detalle de cada publicación.

**`ProfileFields.showOnMap`** (aditivo, §13): `boolean`, por defecto `false`. Es el consentimiento explícito para aparecer en el mapa. Migración V7.

**`GET /api/v1/map/participants?role=`** (OPERATOR o ADMIN). `role` es opcional: `PRODUCER` | `CARRIER` | `COLLECTOR`.

```json
[ { "participantId": "uuid", "displayName": "Fundo Lurín", "role": "PRODUCER",
    "locationDescription": "Lurín, Lima", "operationZone": "Valle de Lurín",
    "latitude": -12.275, "longitude": -76.87, "mainProducts": ["BANANA"],
    "vehicleType": null, "vehicleCapacity": null, "vehicleCapacityUnit": null, "activeListings": 2 } ]
```

- Solo aparecen los participantes activos con `showOnMap = true` y coordenadas.
- La ubicación se redondea a 3 decimales (unos 110 m).
- `activeListings` cuenta las publicaciones `ACTIVE`, de producto y de transporte.
- **Nunca** incluye documento, teléfono, correo ni coordenadas exactas.
- La reputación no existe todavía (§13).

## 15. Supervisión y trazabilidad para la web (Sprint 8, ADR-048)

Vistas de **solo lectura** para `ADMIN` y `REGULATOR` (fiscalizador) bajo `/api/v1/oversight`. Se calculan en el servidor a partir de los registros existentes; no hay tablas nuevas de negocio ni datos inferidos. Un campo `null` es un dato no registrado.

**Recortes por rol (los aplica el servidor):**
- `REGULATOR`: sin `unitPrice`, `currency` ni montos de acuerdos; sin `documentMasked`.
- `ADMIN`: precios publicados, montos de acuerdos y documento enmascarado (`DNI •••••678`).
- Ningún rol recibe teléfono ni correo en estas vistas.

### 15.1 Panel — `GET /oversight/dashboard?from=&to=&productType=`
- `from` y `to` son fechas `YYYY-MM-DD` de Lima, ambas inclusive. Por defecto se usan los últimos 30 días. Responde 400 si `from > to` o si el intervalo supera 10 años.
- `productType` es opcional. Filtra publicaciones, lotes, acuerdos, negociaciones del mercado de productos y transportes que llevan lotes de ese producto. No filtra participantes.
- La respuesta `Dashboard` trae `granularity`: `DAY` si el intervalo es de 92 días o menos, `MONTH` si es mayor. Sus bloques:

| Bloque | Campos |
|---|---|
| `participants` | producers, carriers, collectors, total, active, registeredInPeriod, registeredLast30Days |
| `market` | offersActive, offersSold, offersClosed, offersPublishedInPeriod, offersStale, needsActive, needsFulfilled, needsClosed, needsPublishedInPeriod |
| `transport` | requestsActive, requestsInPeriod, operationsActive, inTransit, completed, cancelled, completedInPeriod |
| `negotiations` | open, accepted, rejected, cancelled, expired, averageHoursToAgreement, acceptedSample |
| `lots` | originalLots, subLots, registeredInPeriod, originalsByStage |
| `series[]` | bucket, offersPublished, needsPublished, lotsRegistered, lotEvents, agreements, transportsCompleted |
| `byProduct[]` | productType, activeOffers, activeNeeds, originalLots, agreementsInPeriod |

- En `market`, `offersSold` cuenta las ofertas `FULLY_COMMITTED` y `offersStale` las ofertas activas con más de 30 días.
- El rol de cada participante es el `registrationRole` de su perfil (§13). Si no tiene perfil, se deriva de su tipo: PRODUCER → PRODUCER, CARRIER → CARRIER, INTERMEDIARY → COLLECTOR.

### 15.2 Publicaciones — `GET /oversight/listings`

| Filtro | Valores |
|---|---|
| `listingType` | OFFER, PURCHASE_REQUEST (lista separada por comas) |
| `productType` | lista |
| `status` | ACTIVE, FULLY_COMMITTED, CLOSED (lista) |
| `age` | antigüedad (ver abajo) |
| `from` / `to` | fecha de publicación |
| `q` | ubicación, participante, producto o variedad |
| `participantId` | — |
| `sort` | `createdAt`, `productType`, `quantity`, `participantName`, `status` o `location`, seguido de `,asc` o `,desc` |
| `page`, `size` | `size` ≤ 100 |

**Antigüedad.** `ageDays` son los días completos desde la publicación hasta hoy, o hasta el cierre si está cerrada.

| Filtro `age` (respecto de hoy) | Clasificación `ageCategory` |
|---|---|
| `LT_24H`: 0 días | `RECENT`: 0–3 días |
| `D1_3`: 1–3 días | `NORMAL`: 4–7 días |
| `D4_7`: 4–7 días | `OLD`: 8–30 días |
| `D8_30`: 8–30 días | `VERY_OLD`: más de 30 días |
| `GT_30`: 31 días o más | — |

`ListingRow` agrega `participantName`, `participantRole`, `availableQuantity`, `lotCodes[]` y, solo para ADMIN, `unitPrice` y `currency`.

### 15.3 Directorio — `GET /oversight/participants?role=&status=&q=&sort=` y `GET /oversight/participants/{id}`
- `ParticipantRow` trae los datos de perfil autorizados (ubicación, zona, tipo de negocio, productos principales, vehículo) y `stats`.
- `stats`: lotsRegistered, offersPublished, offersActive, sales, needsPublished, needsActive, purchases, transportsCompleted, transportsActive, transportRequests, lastActivityAt.
- Responde 404 `PARTICIPANT_NOT_FOUND` si no existe.

### 15.4 Historial general — `GET /oversight/activity` y `GET /oversight/activity/summary`
Es una vista compuesta (UNION ALL) de los registros reales. Cada fila apunta a su origen mediante `entityType` y `entityId`.

| `category` | Tipos (`type`) |
|---|---|
| `LOT` | los tipos de `LotEvent` |
| `MARKET` | `OFFER_PUBLISHED`, `NEED_PUBLISHED`, `LISTING_CLOSED` |
| `NEGOTIATION` | `NEGOTIATION_STARTED`, `NEGOTIATION_ACCEPTED`, `NEGOTIATION_REJECTED`, `NEGOTIATION_CANCELLED`, `NEGOTIATION_EXPIRED` |
| `COMMERCE` | `AGREEMENT_COMMERCIAL` |
| `TRANSPORT` | `TRANSPORT_REQUESTED`, `TRANSPORT_OFFERED`, `AGREEMENT_LOGISTICS`, `TRANSPORT_STARTED`, `TRANSPORT_COMPLETED`, `TRANSPORT_CANCELLED`, `DELIVERY_RECORDED` |
| `USERS` | `PARTICIPANT_REGISTERED` |

- Filtros: `from`, `to`, `category` (lista), `type` (lista), `productType` (lista), `participantId` (como actor o como contraparte), `lotCode` y `q`.
- Cada `ActivityRow` trae `title` (texto en es-PE), actor, contraparte, producto, lote, ubicación y cantidad.
- `summary` devuelve totales por categoría y por tipo, y una serie por día o por mes. Sin fechas, cubre los últimos 30 días.

### 15.5 Lotes y trazabilidad

**`GET /oversight/lots`.** Filtros: `q` (código, productor, producto, variedad, origen o registrante), `productType`, `stage`, `original`, `from`/`to` y `sort` (`createdAt`, `code`, `productType` o `producerName`).

`stage` se deriva de los transportes registrados del lote. Si el lote es original, también cuentan los transportes de sus fracciones:

| `stage` | Cuándo |
|---|---|
| `IN_TRANSPORT` | algún transporte está en tránsito o ya llegó |
| `SCHEDULED` | algún transporte está por despachar |
| `DELIVERED` | algún transporte se entregó o se completó |
| `REGISTERED` | no hay transportes |

**`GET /oversight/lots/by-code/{code}`.** Búsqueda exacta, sin distinguir mayúsculas. Responde 404 `LOT_NOT_FOUND` si no existe.

**`GET /oversight/lots/{id}/traceability`** devuelve `LotTraceability`, sin interpolar posiciones ni inferir actores:

| Campo | Contenido |
|---|---|
| `lot` | el lote consultado |
| `publicTraceabilityUrl` | la URL del QR |
| `origin` | productor, cuenta registrante y su rol, lugar (con coordenadas si existen) y fechas |
| `lineage`, `descendants` | genealogía |
| `timeline[]` | eventos del lote, de sus ancestros hasta la separación y de todas sus fracciones; cada uno con `stage` y, si se conoce, `counterpartName` (transportista o comprador) |
| `transports[]` | transportista, contratante, ruta, vehículo, lotes, hitos, puntos GPS (máximo 2000, en orden de captura) y entrega |
| `agreements[]` | acuerdos comerciales; los montos solo para ADMIN |
| `missingData[]` | avisos de los datos que no se registraron |

Valores de `stage` en `timeline[]`: ORIGIN, COMMERCE, DISPATCH, TRANSIT, MOVEMENT, RECEPTION, DELIVERY, GENEALOGY, CORRECTION y OTHER.

**`GET /oversight/map?kind=&productType=&limit=`.** Devuelve `MapPoint[]` solo con coordenadas registradas. Las coordenadas son exactas porque la vista está restringida a ADMIN y REGULATOR. `kind` puede ser:
- `LOT_ORIGIN`: origen de los lotes;
- `OFFER` y `NEED`: publicaciones activas;
- `TRANSPORT`: última posición GPS de cada transporte en tránsito o que ya llegó.

**`GET /oversight/product-types`.** Los tipos de producto que realmente existen, para los filtros.

### 15.6 Exportación CSV — `GET /oversight/export/{listings|participants|activity|lots}` y `GET /oversight/export/lots/{id}/traceability`
- Aceptan los mismos filtros que la vista correspondiente, sin paginar, hasta 50 000 filas.
- Formato:
  - `text/csv; charset=UTF-8` con BOM;
  - `Content-Disposition: attachment; filename="agroruta-<conjunto>-<fecha>.csv"`;
  - separador coma y fin de línea CRLF;
  - comillas cuando el valor contiene comas, comillas o saltos de línea;
  - nulos como celda vacía;
  - instantes en ISO-8601 con el desfase de Lima;
  - un texto que empieza con `=`, `+`, `-` o `@` se antepone con `'`, para evitar la inyección de fórmulas.
- Aplican los mismos recortes por rol que las vistas.
- Un filtro inválido responde 400 antes de abrir la descarga.
- Cada exportación queda en la auditoría (§16).

## 16. Gestión de datos antiguos y auditoría (Sprint 8, ADR-049) — solo ADMIN

### 16.1 Auditoría — `GET /admin/audit-log?action=&from=&to=&page=&size=`
- Cada fila es un `AuditEntry`: `id`, `occurredAt`, `userId`, `username`, `role`, `action`, `entityType`, `entityId` y `details`.
- Acciones registradas: `EXPORT`, `DATA_PURGE`, `USER_CREATED`, `USER_STATUS_CHANGED` y `PARTICIPANT_CREATED`.
- Se guarda en la tabla `admin_audit_log` (migración V8). Solo se inserta: no hay endpoint para modificarla ni para borrarla.

### 16.2 Datos antiguos

**`GET /admin/data-retention/preview?before=YYYY-MM-DD&categories=`** devuelve `RetentionPreview`: `before`, `latestAllowed`, `minAgeDays`, `selected`, `deletable[]`, `protectedData[]` y `total`. `before` debe tener al menos `minAgeDays` días de antigüedad (30 por defecto, `agroruta.retention.min-age-days`); si no, responde 400.

**`POST /admin/data-retention/purge`** recibe `{ "before": "2025-01-01", "categories": [...], "expectedTotal": 7, "confirm": true }` y devuelve 200 `PurgeResult` (`deleted` por categoría, `total` y `auditId`).
- Responde 400 si `confirm` no es `true`.
- Responde 409 `RETENTION_PREVIEW_CHANGED` si el total actual difiere del total confirmado; en ese caso no elimina nada.

La eliminación es física e irreversible, y se hace en una sola transacción. Solo hay tres categorías eliminables:

| Categoría | Qué elimina |
|---|---|
| `ENDED_NEGOTIATIONS` | negociaciones `REJECTED`, `CANCELLED` o `EXPIRED` cerradas antes de la fecha y sin acuerdos, con sus propuestas |
| `CLOSED_PRODUCT_LISTINGS` | publicaciones de productos `CLOSED`, sin acuerdos ni negociaciones restantes, con sus filas de lotes |
| `CLOSED_TRANSPORT_LISTINGS` | lo mismo para las publicaciones de transporte |

**Protegidos.** Lotes, eventos de lote, operaciones de transporte, puntos GPS, entregas, acuerdos comerciales y logísticos, y la auditoría. La vista previa los informa, pero nunca se eliminan.

## 7. Unidades y monedas

Toda cantidad debe incluir unidad. Todo precio, cuando exista, debe incluir moneda y unidad de referencia (por ejemplo PEN por kg). No inferir unidades.
