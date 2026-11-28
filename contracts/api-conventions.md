# Convenciones de API

## Base

- Prefijo: `/api/v1`
- Formato: JSON UTF-8.
- Campos JSON: `camelCase`.
- Fechas/instantes: ISO-8601 con zona u offset; preferir UTC en persistencia.
- Errores: estructura consistente.

Ejemplo de error:

```json
{
  "timestamp": "2026-11-07T10:00:00Z",
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "La cantidad debe ser positiva",
  "details": [
    { "field": "quantity", "message": "must be greater than 0" }
  ],
  "path": "/api/v1/lots"
}
```

## Endpoints conceptuales iniciales

| Método | Ruta | Propósito |
|---|---|---|
| POST | `/api/v1/lots` | Registrar lote |
| GET | `/api/v1/lots/{id}` | Consultar lote operativo |
| GET | `/api/v1/lots` | Listar/buscar lotes operativos |
| GET | `/api/v1/public/traceability/{token}` | Consulta pública del QR |
| GET | `/api/v1/lots/{id}/events` | Historial de eventos |
| POST | `/api/v1/lots/{id}/events` | Registrar evento |
| POST | `/api/v1/offers` | Publicar oferta |
| GET | `/api/v1/offers` | Consultar ofertas |
| POST | `/api/v1/purchase-requests` | Publicar demanda |
| GET | `/api/v1/purchase-requests` | Consultar demandas |

Estos endpoints son una guía de contrato; el agente backend debe confirmar y documentar los endpoints efectivamente implementados. No crear rutas incompatibles sin actualizar este documento.

## Endpoints implementados (Sprint 1, backend)

| Método | Ruta | Estado | Respuestas |
|---|---|---|---|
| POST | `/api/v1/lots` | Implementado | 201 `LotResponse` + cabecera `Location`; 400 `VALIDATION_ERROR` / `MALFORMED_REQUEST` |
| GET | `/api/v1/lots/{id}` | Implementado | 200 `LotResponse`; 400 `VALIDATION_ERROR` (id no UUID); 404 `LOT_NOT_FOUND` |
| GET | `/api/v1/lots` | Implementado (paginado, sin filtros) | 200 `PageResponse<LotSummaryResponse>`; 400 `VALIDATION_ERROR` |
| GET | `/api/v1/public/traceability/{token}` | Implementado, público | 200 `PublicTraceability`; 404 `PUBLIC_TRACEABILITY_NOT_FOUND` |
| GET | `/lote/{token}` | Implementado (conveniencia de desarrollo) | 302 hacia `/api/v1/public/traceability/{token}`; 404 |

Ver DTO en `domain-contracts.md` §2.1.

## Endpoints implementados (Sprint 2, backend)

| Método | Ruta | Respuestas |
|---|---|---|
| POST | `/api/v1/lots/{id}/events` | 201 `LotEventResponse` + `Location`; 400 `VALIDATION_ERROR` / `MALFORMED_REQUEST`; 404 `LOT_NOT_FOUND` |
| GET | `/api/v1/lots/{id}/events?includeAncestors=false` | 200 `LotEventResponse[]` cronológico; con `includeAncestors=true` incluye los eventos de los ancestros hasta la división; 404 |
| POST | `/api/v1/lots/{id}/movements` | 201 `LotEventResponse` (`eventType` = `MOVED`); 400; 404 |
| GET | `/api/v1/lots/{id}/movements` | 200 `LotEventResponse[]` (solo `MOVED`); 404 |
| POST | `/api/v1/lots/{id}/subdivisions` | 201 `SubdivisionResponse`; 400 `VALIDATION_ERROR`; 404 `LOT_NOT_FOUND`; 409 `INSUFFICIENT_AVAILABLE_QUANTITY` |
| GET | `/api/v1/lots/{id}/genealogy` | 200 `GenealogyResponse`; 404 |
| GET | `/api/v1/public/traceability/{token}` | (ampliado) ahora incluye `events` y `genealogy`; ver `domain-contracts.md` §3 |

Compatibilidad: los endpoints del Sprint 1 mantienen su ruta y sus campos. Solo se **agregaron** campos (`availableQuantity`, `rootLotId`, `genealogy`, campos nuevos en los eventos públicos), así que un cliente que ignore los campos desconocidos sigue funcionando.

Los endpoints de marketplace se implementaron en el Sprint 3 (ver la sección siguiente).

## Endpoints implementados (Sprint 3, backend)

En los listados, todos los filtros son opcionales y se combinan con `page`/`size`. En el Sprint 3 ningún endpoint requería autenticación y la identidad se declaraba con `participantId`; desde el Sprint 5, ver **Autenticación y permisos**.

| Método | Ruta | Parámetros / cuerpo | Respuestas |
|---|---|---|---|
| POST | `/api/v1/participants` | `CreateParticipantRequest` | 201 `ParticipantResponse`; 400 |
| GET | `/api/v1/participants/{id}` | — | 200; 404 `PARTICIPANT_NOT_FOUND` |
| GET | `/api/v1/participants` | `participantType`, `capability` | 200 `PageResponse` |
| POST | `/api/v1/offers` | `CreateProductOfferRequest` | 201 `ProductOfferResponse`; 400; 404 `PARTICIPANT_NOT_FOUND`/`LOT_NOT_FOUND`; 409 `PARTICIPANT_NOT_ACTIVE`/`INSUFFICIENT_AVAILABLE_QUANTITY` |
| GET | `/api/v1/offers` | `productType`, `location`, `status`, `participantId` | 200 `PageResponse<ProductOfferResponse>` |
| GET | `/api/v1/offers/{id}` | — | 200; 404 `LISTING_NOT_FOUND` |
| POST | `/api/v1/purchase-requests` | `CreatePurchaseRequestRequest` | 201 `PurchaseRequestResponse`; 400; 404; 409 |
| GET | `/api/v1/purchase-requests` | igual que `/offers` | 200 `PageResponse<PurchaseRequestResponse>` |
| GET | `/api/v1/purchase-requests/{id}` | — | 200; 404 |
| GET | `/api/v1/product-listings` | `listingType` (`OFFER`/`PURCHASE_REQUEST`), `productType`, `location`, `status`, `participantId` | 200 `PageResponse<ProductListingSummary>` |
| POST | `/api/v1/product-listings/{id}/close` | `{ participantId, reason? }` | 200 `ProductListingSummary`; 403 `NOT_LISTING_OWNER`; 409 `LISTING_NOT_ACTIVE` |
| POST | `/api/v1/product-listings/{id}/negotiations` | `OpenProductNegotiationRequest` | 201 `NegotiationResponse`; 400; 404; 409 `LISTING_NOT_ACTIVE`/`INSUFFICIENT_AVAILABLE_QUANTITY` |
| POST | `/api/v1/transport-offers` | `CreateTransportOfferRequest` | 201 `TransportOfferResponse`; 400; 404; 409 |
| GET | `/api/v1/transport-offers/{id}` | — | 200; 404 |
| POST | `/api/v1/transport-requests` | `CreateTransportRequestRequest` | 201 `TransportRequestResponse`; 400; 404 (`AGREEMENT_NOT_FOUND`); 409 |
| GET | `/api/v1/transport-requests/{id}` | — | 200; 404 |
| GET | `/api/v1/transport-listings` | `listingType` (`TRANSPORT_OFFER`/`TRANSPORT_REQUEST`), `location` (origen, destino o rutas), `status`, `refrigeration`, `participantId` | 200 `PageResponse<TransportListingSummary>` |
| POST | `/api/v1/transport-listings/{id}/close` | `{ participantId, reason? }` | 200; 403; 409 |
| POST | `/api/v1/transport-listings/{id}/negotiations` | `OpenTransportNegotiationRequest` | 201; 400; 404; 409 |
| GET | `/api/v1/negotiations/{id}` | — | 200 `NegotiationResponse` (historial completo); 404 `NEGOTIATION_NOT_FOUND` |
| GET | `/api/v1/negotiations` | `participantId`, `listingId`, `status`, `market` (`PRODUCT`/`TRANSPORT`) | 200 `PageResponse` |
| POST | `/api/v1/negotiations/{id}/counteroffers` | `CounterofferRequest` | 200; 400; 403 `NOT_NEGOTIATION_PARTY`; 409 `NEGOTIATION_CLOSED`/`NOT_YOUR_TURN`/`NEGOTIATION_EXPIRED`/`LISTING_NOT_ACTIVE`/`INSUFFICIENT_AVAILABLE_QUANTITY`/`CONCURRENT_MODIFICATION` |
| POST | `/api/v1/negotiations/{id}/accept` | `{ participantId }` | 200 `AcceptanceResponse`; 403; 409 (los mismos y `INSUFFICIENT_AVAILABLE_QUANTITY`) |
| POST | `/api/v1/negotiations/{id}/reject` | `{ participantId, reason? }` | 200; 403; 409 |
| POST | `/api/v1/negotiations/{id}/cancel` | `{ participantId, reason? }` | 200 (cualquiera de las partes, sin turno); 403; 409 |
| GET | `/api/v1/commercial-agreements/{id}` | — | 200 `CommercialAgreementResponse`; 404 `AGREEMENT_NOT_FOUND` |
| GET | `/api/v1/commercial-agreements` | `participantId`, `lotId`, `rootLotId` (toda la genealogía), `status` | 200 `PageResponse` (historial comercial) |
| POST | `/api/v1/commercial-agreements/{id}/cancel` | `{ participantId, reason? }` | 200; 403 `NOT_AGREEMENT_PARTY`; 409 `AGREEMENT_NOT_ACTIVE` |
| GET | `/api/v1/logistics-agreements/{id}` | — | 200 `LogisticsAgreementResponse`; 404 |
| GET | `/api/v1/logistics-agreements` | `participantId`, `relatedCommercialAgreementId`, `status` | 200 `PageResponse` |
| POST | `/api/v1/logistics-agreements/{id}/cancel` | `{ participantId, reason? }` | 200; 403; 409 |

Los acuerdos no tienen `POST` directo: solo se crean al aceptar una negociación. Los DTO están en `domain-contracts.md` §5.1, §8, §9 y §10.

Compatibilidad: los endpoints de los Sprints 1 y 2 no cambiaron. Solo se agregó `committedQuantity` a las respuestas de lotes.

## Endpoints implementados (Sprint 4, backend)

| Método | Ruta | Cuerpo / parámetros | Respuestas |
|---|---|---|---|
| POST | `/api/v1/logistics-agreements/{id}/transport-operations` | `CreateTransportOperationRequest` | 201 `TransportOperationResponse`; 403 `NOT_TRANSPORT_CARRIER`; 404 `AGREEMENT_NOT_FOUND`; 409 `AGREEMENT_NOT_ACTIVE`/`TRANSPORT_OPERATION_ALREADY_EXISTS`/`INSUFFICIENT_AVAILABLE_QUANTITY` |
| GET | `/api/v1/transport-operations/{id}` | — | 200; 404 `TRANSPORT_OPERATION_NOT_FOUND` |
| GET | `/api/v1/transport-operations` | `participantId`, `status`, `logisticsAgreementId`, `lotId`, `rootLotId` | 200 `PageResponse` |
| POST | `/api/v1/transport-operations/{id}/assign` | `AssignVehicleRequest` | 200; 400; 403; 409 `INVALID_TRANSPORT_TRANSITION` |
| POST | `/api/v1/transport-operations/{id}/prepare` | `PrepareRequest` | 200; 400; 403; 404 `LOT_NOT_FOUND`; 409 `INVALID_TRANSPORT_TRANSITION`/`INSUFFICIENT_AVAILABLE_QUANTITY` |
| POST | `/api/v1/transport-operations/{id}/start` | `MilestoneRequest` | 200; 400; 403; 409 |
| POST | `/api/v1/transport-operations/{id}/arrive` | `MilestoneRequest` | 200; 400; 403; 409 |
| POST | `/api/v1/transport-operations/{id}/delivery` | `DeliveryRequest` | 201 `DeliveryResponse`; 400; 403 `NOT_AUTHORIZED_RECEIVER`; 409 |
| GET | `/api/v1/transport-operations/{id}/delivery` | — | 200; 404 `DELIVERY_NOT_FOUND` |
| POST | `/api/v1/transport-operations/{id}/complete` | `MilestoneRequest` | 200; 403; 409 |
| POST | `/api/v1/transport-operations/{id}/cancel` | `{ participantId, reason? }` | 200; 403 `NOT_TRANSPORT_PARTY`; 409 |
| POST | `/api/v1/transport-operations/{id}/tracking-points` | `{ points: [...] }` (1–500) | 200 `BatchResult`; 400 (lote vacío o mal formado); 404; 409 `TRACKING_NOT_ACTIVE`/`DATA_INTEGRITY_CONFLICT` (reenvío simultáneo: reintentar) |
| GET | `/api/v1/transport-operations/{id}/tracking-points` | `from`, `to` (ISO-8601), `page`, `size` (≤ 100) | 200 `PageResponse` ordenado por `capturedAt` |
| GET | `/api/v1/transport-operations/{id}/tracking-points/latest` | — | 200; 404 `TRACKING_POINT_NOT_FOUND` |
| POST | `/api/v1/transport-operations/{id}/environmental-observations` | `{ observations: [...] }` (1–500) | 200 `BatchResult`; 409 `OBSERVATIONS_NOT_ACTIVE` |
| GET | `/api/v1/transport-operations/{id}/environmental-observations` | `variable`, `sourceType`, `scope`, `from`, `to`, `page`, `size` | 200 `PageResponse` |

Además, `POST /api/v1/logistics-agreements/{id}/cancel` (Sprint 3) ahora responde `409 TRANSPORT_ALREADY_STARTED` si el transporte ya inició.

GPS y observaciones van **solo por REST** (no se usa WebSocket). Los DTO están en `domain-contracts.md` §6.1–§6.4.

## Autenticación y permisos (Sprint 5, ADR-042)

**Incompatible con los clientes anteriores:** todo endpoint, salvo los públicos, exige `Authorization: Bearer <accessToken>`.

| Método | Ruta | Quién | Respuestas |
|---|---|---|---|
| POST | `/api/v1/auth/login` | público | 200 `LoginResponse`; 401 `INVALID_CREDENTIALS` (usuario inexistente, contraseña incorrecta o cuenta deshabilitada: misma respuesta) |
| POST | `/api/v1/auth/register` | público (Sprint 6, ADR-044) | 201 `LoginResponse`; 400 `VALIDATION_ERROR` (`details[].field` = `profile.x`); 409 `EMAIL_TAKEN` |
| GET | `/api/v1/auth/me` | cualquier cuenta | 200 `UserResponse` |
| GET | `/api/v1/profile` | OPERATOR (Sprint 6) | 200 `ProfileResponse` (§13); 403 `PROFILE_REQUIRES_OPERATOR` |
| PUT | `/api/v1/profile` | OPERATOR (Sprint 6) | 200 `ProfileResponse`; 400; 409 `EMAIL_TAKEN` |
| GET | `/api/v1/map/participants?role=` | OPERATOR, ADMIN (Sprint 7, ADR-047) | 200 `MapParticipant[]` (§14); solo con consentimiento `showOnMap` |
| GET | `/ws` (WebSocket + STOMP) | handshake público; CONNECT con `Authorization: Bearer` (Sprint 7, ADR-046) | ver `contracts/realtime-events.md` |
| POST | `/api/v1/users` | ADMIN | 201 `UserResponse`; 400; 404 `PARTICIPANT_NOT_FOUND`; 409 `USERNAME_TAKEN` |
| GET | `/api/v1/users` | ADMIN | 200 `PageResponse<UserResponse>` |
| POST | `/api/v1/users/{id}/status` | ADMIN | cuerpo `{ "status": "ACTIVE" }` o `{ "status": "DISABLED" }` → 200; 403 `CANNOT_DISABLE_SELF`; 404 `USER_NOT_FOUND` |
| GET | `/api/v1/reports/summary?from=&to=` | ADMIN, REGULATOR | 200 `ReportSummary` (§12); 400 si `from` ≥ `to` |
| GET | `/api/v1/oversight/**` (panel, publicaciones, directorio, historial, lotes, trazabilidad, mapa, exportación CSV) | ADMIN, REGULATOR (Sprint 8, ADR-048) | ver `domain-contracts.md` §15; el fiscalizador no recibe precios ni documentos |
| GET | `/api/v1/admin/audit-log` | ADMIN (Sprint 8, ADR-049) | 200 `PageResponse<AuditEntry>` (§16.1) |
| GET | `/api/v1/admin/data-retention/preview?before=&categories=` | ADMIN (Sprint 8) | 200 `RetentionPreview`; 400 si la fecha es muy reciente |
| POST | `/api/v1/admin/data-retention/purge` | ADMIN (Sprint 8) | 200 `PurgeResult`; 400 sin `confirm: true`; 409 `RETENTION_PREVIEW_CHANGED` |

**Matriz de permisos (aplicada por el servidor).** Las acciones administrativas (exportaciones, eliminación de datos, cuentas y participantes) quedan en `GET /admin/audit-log`. CORS expone `Content-Disposition` para el nombre de las descargas CSV.


| Recurso | Público | REGULATOR | ADMIN | OPERATOR |
|---|---|---|---|---|
| `POST /auth/login`, `POST /auth/register`, `GET /public/**`, `GET /lote/**` | sí | sí | sí | sí |
| `GET`/`PUT /profile` (perfil propio) | no | no | no | sí |
| `GET /reports/**` | no | sí | sí | no |
| `GET /oversight/**` (supervisión y trazabilidad, solo lectura) | no | sí (sin precios ni documentos) | sí | no |
| `/admin/**` (auditoría y datos antiguos) | no | no | sí | no |
| `/users/**`, `POST /participants` | no | no | sí | no |
| Otros `GET /api/v1/**` | no | no | sí (todo) | sí (con las restricciones de abajo) |
| Otros `POST /api/v1/**` (lotes, eventos, marketplace, transporte, GPS) | no | no | no | sí |

**Reglas de identidad para OPERATOR** (cada cuenta OPERATOR representa un participante):
- **Cuerpo de las peticiones:** `participantId`, `sellerParticipantId`, `buyerParticipantId`, `requesterParticipantId`, `carrierParticipantId` y `receiverParticipantId` deben ser su propio participante → si no, `403 IDENTITY_MISMATCH`. Los DTO no cambian.
- **Listados de negociaciones, acuerdos comerciales, acuerdos logísticos y transportes:** exigen `?participantId=` igual al propio → si no, `403 PARTICIPANT_SCOPE_REQUIRED`.
- **Detalle de esos recursos y sus subrecursos** (GPS, observaciones, entrega): solo las partes → si no, `403 NOT_A_PARTY`. En un transporte son partes el transportista, el contratante y, si hay acuerdo comercial vinculado, su vendedor y su comprador.
- **GPS y observaciones** (`POST .../tracking-points`, `.../environmental-observations`): solo el transportista → `403 NOT_TRANSPORT_CARRIER`.
- **Registrar un lote:** requiere la capacidad `PRODUCER`, `INTERMEDIARY` o `COLLECTOR` → si no, `403 LOT_REGISTRATION_NOT_ALLOWED`. El lote guarda `registeredByParticipantId`.

**Token:** JWT HS256 (`iss = agroruta`), vigencia `JWT_TTL` (por defecto 8 h), sin estado en el servidor. Una cuenta deshabilitada deja de autenticarse en la siguiente petición (`401`), aunque su token no haya vencido.

### Códigos de error en uso

| `code` | HTTP | Cuándo |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Bean Validation o reglas cruzadas; `details[]` indica `field` y `message` |
| `MALFORMED_REQUEST` | 400 | JSON inválido o valor de enum desconocido (p. ej. `unit`) |
| `LOT_NOT_FOUND` | 404 | Lote inexistente |
| `INSUFFICIENT_AVAILABLE_QUANTITY` | 409 | (Sprint 2/3) La división, la oferta, la propuesta o la aceptación supera lo disponible (lote, publicación, capacidad o carga); `details[0]` indica lo solicitado y lo disponible |
| `PARTICIPANT_NOT_FOUND` | 404 | (Sprint 3) Participante inexistente |
| `PARTICIPANT_NOT_ACTIVE` | 409 | (Sprint 3) Participante inactivo |
| `LISTING_NOT_FOUND` | 404 | (Sprint 3) Publicación inexistente (o de otro tipo en `/offers/{id}` vs `/purchase-requests/{id}`) |
| `LISTING_NOT_ACTIVE` | 409 | (Sprint 3) Publicación cerrada o sin disponible para nuevas negociaciones |
| `NOT_LISTING_OWNER` | 403 | (Sprint 3) Solo quien publicó puede cerrar |
| `NEGOTIATION_NOT_FOUND` | 404 | (Sprint 3) |
| `NEGOTIATION_CLOSED` | 409 | (Sprint 3) Negociación en estado terminal |
| `NOT_YOUR_TURN` | 409 | (Sprint 3) Debe responder la otra parte |
| `NOT_NEGOTIATION_PARTY` | 403 | (Sprint 3) El participante no es parte |
| `NEGOTIATION_EXPIRED` | 409 | (Sprint 3) Venció la última propuesta (queda persistida como `EXPIRED`) |
| `AGREEMENT_NOT_FOUND` | 404 | (Sprint 3) Acuerdo comercial o logístico inexistente |
| `AGREEMENT_NOT_ACTIVE` | 409 | (Sprint 3) El acuerdo ya fue cancelado |
| `NOT_AGREEMENT_PARTY` | 403 | (Sprint 3) Solo las partes pueden cancelar |
| `CONCURRENT_MODIFICATION` | 409 | (Sprint 3) Dos acciones simultáneas sobre la misma negociación; consultar el estado y reintentar |
| `DATA_INTEGRITY_CONFLICT` | 409 | (Sprint 3) Se violó una restricción de BD (p. ej. una carrera); sin detalles internos |
| `TRANSPORT_OPERATION_NOT_FOUND` | 404 | (Sprint 4) |
| `TRANSPORT_OPERATION_ALREADY_EXISTS` | 409 | (Sprint 4) El acuerdo logístico ya tiene una operación no cancelada |
| `INVALID_TRANSPORT_TRANSITION` | 409 | (Sprint 4) Acción no permitida en el estado actual de la operación |
| `NOT_TRANSPORT_CARRIER` | 403 | (Sprint 4) Solo el transportista |
| `NOT_TRANSPORT_PARTY` | 403 | (Sprint 4) Solo el transportista o el contratante pueden cancelar |
| `NOT_AUTHORIZED_RECEIVER` | 403 | (Sprint 4) El receptor no es el contratante ni el comprador vinculado |
| `TRANSPORT_ALREADY_STARTED` | 409 | (Sprint 4) No se cancela un acuerdo logístico con el transporte iniciado |
| `TRACKING_NOT_ACTIVE` | 409 | (Sprint 4) El transporte no ha iniciado (o fue cancelado) |
| `OBSERVATIONS_NOT_ACTIVE` | 409 | (Sprint 4) Igual que el anterior, para observaciones ambientales |
| `TRACKING_POINT_NOT_FOUND` | 404 | (Sprint 4) Aún no hay posiciones |
| `DELIVERY_NOT_FOUND` | 404 | (Sprint 4) Aún no hay entrega registrada |
| `PUBLIC_TRACEABILITY_NOT_FOUND` | 404 | Token inexistente, revocado o mal formado (misma respuesta en todos los casos) |
| `UNAUTHENTICATED` | 401 | (Sprint 5) Falta el token, no es válido, venció o la cuenta está deshabilitada |
| `INVALID_CREDENTIALS` | 401 | (Sprint 5) Login fallido |
| `FORBIDDEN_ROLE` | 403 | (Sprint 5) El rol de la cuenta no permite el endpoint |
| `IDENTITY_MISMATCH` | 403 | (Sprint 5) El cuerpo declara un participante distinto del autenticado |
| `PARTICIPANT_SCOPE_REQUIRED` | 403 | (Sprint 5) Listado privado sin `participantId` propio |
| `NOT_A_PARTY` | 403 | (Sprint 5) Detalle privado consultado por quien no es parte |
| `LOT_REGISTRATION_NOT_ALLOWED` | 403 | (Sprint 5) El participante no tiene una capacidad que permita registrar lotes |
| `USERNAME_TAKEN` | 409 | (Sprint 5) Nombre de usuario existente |
| `USER_NOT_FOUND` | 404 | (Sprint 5) |
| `CANNOT_DISABLE_SELF` | 403 | (Sprint 5) Un administrador no se deshabilita a sí mismo |
| `EMAIL_TAKEN` | 409 | (Sprint 6) El correo ya está registrado (registro o primer perfil) |
| `PROFILE_REQUIRES_OPERATOR` | 403 | (Sprint 6) Solo una cuenta OPERATOR tiene perfil de participante |
| `RETENTION_PREVIEW_CHANGED` | 409 | (Sprint 8) Los registros eliminables cambiaron desde la vista previa confirmada; no se eliminó nada |
| `NOT_FOUND` | 404 | Ruta inexistente |
| `METHOD_NOT_ALLOWED` | 405 | Método HTTP no soportado |
| `INTERNAL_ERROR` | 500 | Error no controlado (sin detalles internos) |

## QR

El QR representa una URL pública:
`https://<dominio-publico>/lote/<publicToken>`

El backend debe:
- generar un token criptográficamente aleatorio;
- almacenar una relación token-lote;
- no exponer el token en respuestas operativas innecesarias;
- permitir revocación/rotación;
- devolver solo datos públicos;
- validar que el token exista y esté activo.

En desarrollo local, documentar la URL base configurable mediante variable de entorno. No codificar dominios de producción.

Implementación (Sprint 1): la URL base es `PUBLIC_TRACEABILITY_BASE_URL` (por defecto `http://localhost:8080/lote`) y la URL final es `<base>/<publicToken>`. El backend atiende `GET /lote/{token}` y redirige (302) a la consulta JSON pública; cuando `web_frontend` publique una página `/lote/:token`, basta con apuntar la variable a ese dominio. Token: 32 bytes aleatorios (`SecureRandom`) en Base64 URL-safe sin relleno. Revocación: modelada (`ACTIVE`/`REVOKED`); endpoint de rotación pendiente.

## Paginación

Cuando se implemente listado paginado, usar una convención uniforme, por ejemplo:
`page`, `size`, `sort`; documentar la forma de respuesta y reutilizarla en todos los clientes.

Implementado (Sprint 1): parámetros `page` (≥ 0, por defecto 0) y `size` (1–100, por defecto 20). `sort` aún no se admite (orden fijo por `createdAt` descendente). Forma de respuesta:

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```
