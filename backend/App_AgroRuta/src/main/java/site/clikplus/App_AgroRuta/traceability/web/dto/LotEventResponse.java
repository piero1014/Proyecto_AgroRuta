package site.clikplus.App_AgroRuta.traceability.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventSource;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;

/** Vista operativa de un evento (LotEvent del contrato). No se usa en endpoints publicos. */
public record LotEventResponse(
        UUID id,
        UUID lotId,
        String lotCode,
        LotEventType eventType,
        LotEventSource source,
        Instant occurredAt,
        Instant recordedAt,
        String description,
        LocationResponse location,
        LocationResponse fromLocation,
        LocationResponse toLocation,
        BigDecimal quantity,
        LotUnit unit,
        String actorName,
        boolean publicVisible,
        UUID relatedLotId,
        UUID relatedEventId,
        UUID relatedOperationId) {

    public static LotEventResponse of(LotEvent e, String lotCode) {
        return new LotEventResponse(e.getId(), e.getLotId(), lotCode, e.getEventType(), e.getSource(),
                e.getOccurredAt(), e.getRecordedAt(), e.getDescription(), toResponse(e.getLocation()),
                toResponse(e.getFromLocation()), toResponse(e.getToLocation()), Quantities.normalize(e.getQuantity()),
                e.getUnit(), e.getActorName(), e.isPublicVisible(), e.getRelatedLotId(), e.getRelatedEventId(),
                e.getRelatedOperationId());
    }

    private static LocationResponse toResponse(EventLocation l) {
        return l == null ? null : new LocationResponse(l.description(), l.latitude(), l.longitude());
    }
}
