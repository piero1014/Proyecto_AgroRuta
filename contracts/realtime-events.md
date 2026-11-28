# Eventos en tiempo real (Sprint 7, ADR-046)

WebSocket no reemplaza REST ni la persistencia en PostgreSQL. **REST realiza y persiste la operación; WebSocket solo comunica que ocurrió.** El backend publica cada evento después de que la transacción se confirmó. Si un evento se pierde, el cliente recupera el estado por REST.

## Conexión

- **Endpoint:** `ws(s)://<host>:<puerto>/ws` (STOMP 1.2 sobre WebSocket nativo, sin SockJS). Broker simple en memoria; no se usan Kafka, Redis ni RabbitMQ.
- **CONNECT:**
  - exige la cabecera STOMP `Authorization: Bearer <accessToken>`, el mismo JWT de la API REST;
  - la cuenta debe estar activa. Desde el Sprint 8 (ADR-048) también conecta el `REGULATOR`, que solo puede suscribirse al tema de supervisión;
  - si falla, el servidor responde con un frame `ERROR` cuyo mensaje empieza por `UNAUTHENTICATED` o `FORBIDDEN_ROLE`, y cierra la conexión.
- **SUBSCRIBE permitido** (cualquier otro destino → `ERROR FORBIDDEN_DESTINATION` y cierre):
  - `/user/queue/events`: eventos privados de la cuenta;
  - `/topic/market/offers`, `/topic/market/purchase-requests`, `/topic/market/transport-requests` y `/topic/market/transport-offers`: mercado (los dos destinos anteriores solo para OPERATOR y ADMIN);
  - `/topic/oversight/activity` (solo ADMIN y REGULATOR, Sprint 8): un aviso por cada evento publicado, con el mismo `eventType`, `entityId` y `actorParticipantId`, y `payload` **vacío**. Los paneles web solo lo usan para recargar sus agregados por REST.
- **SEND** del cliente está prohibido: toda operación se hace por REST.
- **Heartbeat:** 20 s en cada sentido.
- **Reconexión:** el cliente reintenta (la app, cada 5 s). Al reconectar, la app recarga por REST lo que muestra (evento local `client.resync`).

## Sobre de evento

```json
{
  "eventId": "uuid",
  "eventType": "negotiation.counteroffered",
  "occurredAt": "2026-11-25T20:30:00Z",
  "entityId": "uuid",
  "actorParticipantId": "uuid",
  "payload": { }
}
```

- **`eventId`:** único. El cliente descarta los duplicados.
- **`occurredAt`:** texto ISO-8601 en UTC.
- **`entityId`:** la publicación, la negociación o la operación afectada.
- **`actorParticipantId`:** quién hizo la acción (para no notificarse a sí mismo).
- **`payload`:** solo lo necesario para actualizar la vista. El detalle se consulta por REST.

## Eventos implementados

| `eventType` | Destino | Quién lo recibe | `payload` |
|---|---|---|---|
| `market.listing.created` | `/topic/market/{tipo}` | cuentas suscritas al tipo de publicación | datos públicos del resumen: `listingId`, `listingType`, `participantId`, `productType` o `cargoDescription`, `quantity`, `unit`, `locationDescription` u `originDescription`/`destinationDescription`, `latitude`, `longitude`, `price`, `currency`, `date`, `status` |
| `market.listing.updated` | `/topic/market/{tipo}` | igual | igual; se emite cuando se acepta una negociación y cambia lo disponible |
| `market.listing.closed` | `/topic/market/{tipo}` | igual | igual |
| `negotiation.created` | `/user/queue/events` | solo las 2 partes | `negotiationId`, `market`, `listingId`, `status`, `awaitingResponseFrom`, `quantity`, `unit`, `unitPrice`, `pricingBasis`, `currency`, `totalAmount` |
| `negotiation.counteroffered` | igual | igual | igual |
| `negotiation.accepted` | igual | igual | igual + `commercialAgreementId` o `logisticsAgreementId` |
| `negotiation.rejected` / `negotiation.cancelled` | igual | igual | igual |
| `transport.status.changed` | `/user/queue/events` | transportista, contratante y, si hay acuerdo comercial vinculado, su vendedor y su comprador | `operationId`, `logisticsAgreementId`, `status`, `cargoDescription` |

Equivalencia con los nombres del pedido del producto:

| Nombre del pedido | Evento implementado |
|---|---|
| NEW_MARKET_NEED, NEW_PRODUCT, TRANSPORT_REQUEST_CREATED | `market.listing.created` |
| NEW_OFFER | `negotiation.created` |
| COUNTER_OFFER_CREATED | `negotiation.counteroffered` |
| OFFER_ACCEPTED, TRANSPORT_ACCEPTED | `negotiation.accepted` |
| OFFER_REJECTED | `negotiation.rejected` |
| NEGOTIATION_UPDATED | cualquier `negotiation.*` |
| TRANSPORT_STATUS_CHANGED | `transport.status.changed` |
| NEW_ACTIVITY | sin evento propio: Actividad se recarga con los eventos privados |

## Distribución y privacidad

- **Datos públicos:** los temas del mercado solo llevan lo que ya es público para cualquier operador en `GET /product-listings` y `GET /transport-listings`. Nunca llevan contactos, documentos ni precios negociados.
- **Datos privados:** las negociaciones y el transporte van por destinos de usuario (`/user/queue/events`). El servidor los envía únicamente a las cuentas de los participantes que son parte. Un tercero no puede suscribirse a una negociación ajena: no existen temas por negociación y cualquier destino fuera de la lista se rechaza.
- **Relevancia por rol** (la app se suscribe solo a lo suyo):
  - productor → `purchase-requests` (necesidades);
  - acopiador → `offers` (productos);
  - transportista → `transport-requests` (cargas).
- **Tracking GPS en vivo:** queda para un incremento posterior. Los puntos se siguen enviando por REST y el mapa no los muestra en vivo.
