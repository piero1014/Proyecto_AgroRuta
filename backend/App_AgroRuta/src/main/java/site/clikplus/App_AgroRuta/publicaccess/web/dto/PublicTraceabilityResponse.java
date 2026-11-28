package site.clikplus.App_AgroRuta.publicaccess.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/**
 * Respuesta publica del QR (PublicTraceability en contracts/domain-contracts.md §3).
 * Solo contiene campos clasificados como publicos: sin IDs internos, tokens, actores, cantidades disponibles,
 * precios, contactos ni datos personales. Las unicas coordenadas publicas son las del recorrido de transporte,
 * reducidas (ADR-050); la ubicacion de origen es solo texto.
 * <p>
 * Los campos desde {@code registeredAt} en adelante son aditivos (Sprint 9, ADR-050): los clientes anteriores
 * los ignoran.
 */
public record PublicTraceabilityResponse(
        String lotCode,
        Product product,
        Origin origin,
        LocalDate productionDate,
        LocalDate harvestDate,
        Quantity quantity,
        List<PublicEvent> events,
        Instant lastUpdatedAt,
        Genealogy genealogy,
        Instant registeredAt,
        Status status,
        Days timeSinceRegistration,
        MarketAge marketAge,
        ConditionEstimate conditionEstimate,
        Route route,
        List<EnvironmentSummary> environment) {

    public record Product(String type, String variety) {
    }

    public record Origin(String publicProducerName, String locationDescription) {
    }

    public record Quantity(BigDecimal value, LotUnit unit) {
    }

    /**
     * Evento publico (solo eventos con publicVisible = true). Para un sublote incluye eventos de sus ancestros
     * hasta la division; {@code lotCode} indica a que lote pertenece cada evento.
     * {@code fromLocationDescription}/{@code toLocationDescription} solo se informan en movimientos (MOVED).
     * {@code title} (aditivo): texto breve para el consumidor (p. ej. "Salida hacia el transporte").
     */
    public record PublicEvent(String type, Instant occurredAt, String locationDescription, String description,
            String lotCode, String fromLocationDescription, String toLocationDescription, String title) {
    }

    /**
     * Genealogia publica minima: codigos legibles del linaje (sin IDs ni tokens de otros lotes).
     *
     * @param isSubLot       true si el lote proviene de una division
     * @param originalLotCode codigo del lote original
     * @param parentLotCode  codigo del padre directo, o null si es original
     * @param lineage        codigos desde el lote original hasta el padre directo
     * @param subLotCount    cantidad de sublotes directos derivados de este lote
     */
    public record Genealogy(boolean isSubLot, String originalLotCode, String parentLotCode, List<String> lineage,
            int subLotCount) {
    }

    /** Etapa logistica derivada de los transportes registrados: REGISTERED, SCHEDULED, IN_TRANSPORT, DELIVERED. */
    public record Status(String code, String label) {
    }

    public record Days(long days) {
    }

    /**
     * Tiempo en mercado: dias desde la primera oferta publicada que incluye el lote (o su lote padre) hasta hoy si
     * alguna oferta sigue activa, o hasta su ultimo cierre/compromiso. NO es la edad del producto. Nulo si el lote
     * nunca se ofrecio.
     */
    public record MarketAge(Instant firstPublishedAt, Instant until, long days, boolean onMarket) {
    }

    /**
     * Indicador orientativo de frescura por tiempo transcurrido (metodo documentado en el contrato §3.1). No
     * certifica inocuidad ni aptitud para consumo. level: RECENT | NORMAL | PROLONGED | EXTENDED |
     * INSUFFICIENT_DATA; confidence: MEDIUM | LOW | null.
     */
    public record ConditionEstimate(String level, String label, String confidence, String referenceType,
            LocalDate referenceDate, Long elapsedDays, List<String> factors, String method, String disclaimer) {
    }

    /** Punto publico del recorrido: coordenadas redondeadas a 2 decimales (~1,1 km). */
    public record RoutePoint(double latitude, double longitude, Instant capturedAt, String label) {
    }

    /** Tramo de transporte publico: sin transportista, placa, conductor ni precios. */
    public record RouteLeg(String status, String statusLabel, String originDescription, String destinationDescription,
            Instant startedAt, Instant arrivedAt, Instant deliveredAt, Long durationMinutes, int registeredPoints,
            List<RoutePoint> points) {
    }

    /** Recorrido del lote; {@code legs} vacio si no hay transportes registrados. */
    public record Route(List<RouteLeg> legs, String precisionNote) {
    }

    /**
     * Resumen de observaciones ambientales por variable, ambito y fuente (sin lecturas individuales).
     * measured = false para estimaciones meteorologicas. Nunca representa la temperatura interna del producto.
     */
    public record EnvironmentSummary(String variable, String unit, String scope, String sourceType, boolean measured,
            BigDecimal min, BigDecimal max, BigDecimal average, long count, Instant firstCapturedAt,
            Instant lastCapturedAt, String interpretation) {
    }
}
