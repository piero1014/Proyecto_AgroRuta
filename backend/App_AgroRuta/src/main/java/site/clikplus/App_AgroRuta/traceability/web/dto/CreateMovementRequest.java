package site.clikplus.App_AgroRuta.traceability.web.dto;

import java.time.OffsetDateTime;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;

/**
 * Cuerpo de POST /api/v1/lots/{id}/movements: traslado fisico del lote entre dos ubicaciones.
 * Registra ubicacion/custodia; no cambia la propiedad comercial del lote.
 */
public record CreateMovementRequest(
        @NotNull @Valid LocationRequest origin,
        @NotNull @Valid LocationRequest destination,
        @NotNull OffsetDateTime occurredAt,
        @Size(max = 500) String description,
        @Size(max = 150) String actorName,
        Boolean publicVisible) {
}
