package site.clikplus.App_AgroRuta.reporting.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Reporte agregado (ADR-043, contracts/domain-contracts.md §12). Solo conteos y sumas: no contiene nombres,
 * identificadores, precios, placas, coordenadas ni contactos.
 */
public record ReportSummary(
        Instant generatedAt,
        Instant from,
        Instant to,
        Lots lots,
        Marketplace marketplace,
        Transport transport,
        List<MonthBucket> monthly) {

    public record Lots(long originalLots, long subLots, List<ProductAggregate> byProduct) {
    }

    /** registeredQuantity suma solo lotes originales (los sublotes ya estan contenidos en ellos). */
    public record ProductAggregate(String productType, String unit, long originalLots, long subLots,
            BigDecimal registeredQuantity) {
    }

    public record Marketplace(List<StatusCount> productListings, List<StatusCount> transportListings,
            List<StatusCount> negotiations, Map<String, Long> commercialAgreementsByStatus,
            List<UnitQuantity> agreedQuantityByUnit, Map<String, Long> logisticsAgreementsByStatus) {
    }

    /** group = tipo de publicacion o mercado de la negociacion. */
    public record StatusCount(String group, String status, long count) {
    }

    public record UnitQuantity(String unit, BigDecimal quantity) {
    }

    public record Transport(Map<String, Long> operationsByStatus, Map<String, Long> deliveriesByReceptionStatus,
            List<DeliveredQuantity> deliveredByUnit, Tracking tracking, Map<String, Long> observationsBySource) {
    }

    public record DeliveredQuantity(String unit, BigDecimal transported, BigDecimal delivered, BigDecimal notReceived) {
    }

    public record Tracking(long points, Double averageAccuracyMeters, long operationsWithPoints) {
    }

    /** Mes en hora de Lima (YYYY-MM). */
    public record MonthBucket(String month, long originalLots, long transportsStarted, long transportsCompleted,
            long commercialAgreements) {
    }
}
