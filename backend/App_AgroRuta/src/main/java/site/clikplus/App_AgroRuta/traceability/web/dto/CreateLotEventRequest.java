package site.clikplus.App_AgroRuta.traceability.web.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;

/**
 * Cuerpo de POST /api/v1/lots/{id}/events. Solo se aceptan tipos con registro USER
 * (PRODUCED, HARVESTED, RECEIVED, DISPATCHED, IN_TRANSIT, DELIVERED, CORRECTION_RECORDED).
 */
public record CreateLotEventRequest(
        @NotNull LotEventType eventType,
        @NotNull OffsetDateTime occurredAt,
        @NotBlank @Size(max = 500) String description,
        @Valid LocationRequest location,
        @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
        LotUnit unit,
        @Size(max = 150) String actorName,
        Boolean publicVisible,
        UUID correctsEventId) {
}
