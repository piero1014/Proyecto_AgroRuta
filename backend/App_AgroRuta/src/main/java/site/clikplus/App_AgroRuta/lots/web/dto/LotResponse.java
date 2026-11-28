package site.clikplus.App_AgroRuta.lots.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.domain.TraceabilityStatus;

/**
 * Vista operativa de un lote (ProductLot del contrato).
 *
 * @param publicTraceabilityUrl URL que se codifica en el QR. Solo se incluye en el alta (POST), la
 *                              consulta por id y la division; no se incluye en listados. Puede ser null si
 *                              el lote no tiene token activo.
 * @param availableQuantity     (Sprint 2) cantidad aun no asignada a sublotes
 * @param rootLotId             (Sprint 2) lote original de la genealogia; igual a {@code id} si es original
 */
public record LotResponse(
        UUID id,
        String code,
        String productType,
        String variety,
        BigDecimal quantity,
        LotUnit unit,
        LocationResponse productionLocation,
        String producerName,
        LocalDate productionDate,
        LocalDate harvestDate,
        Instant createdAt,
        UUID parentLotId,
        TraceabilityStatus traceabilityStatus,
        String publicTraceabilityUrl,
        BigDecimal availableQuantity,
        UUID rootLotId,
        BigDecimal committedQuantity,
        UUID registeredByParticipantId) {
}
