package site.clikplus.App_AgroRuta.lots.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.domain.TraceabilityStatus;

/** Elemento del listado GET /api/v1/lots. No incluye la URL/token publico. */
public record LotSummaryResponse(
        UUID id,
        String code,
        String productType,
        String variety,
        BigDecimal quantity,
        LotUnit unit,
        String locationDescription,
        String producerName,
        LocalDate productionDate,
        LocalDate harvestDate,
        Instant createdAt,
        UUID parentLotId,
        TraceabilityStatus traceabilityStatus,
        BigDecimal availableQuantity,
        UUID rootLotId,
        BigDecimal committedQuantity) {
}
