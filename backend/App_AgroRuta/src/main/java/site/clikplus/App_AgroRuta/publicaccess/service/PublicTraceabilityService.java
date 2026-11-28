package site.clikplus.App_AgroRuta.publicaccess.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.service.LotFamily;
import site.clikplus.App_AgroRuta.publicaccess.domain.PublicTokenStatus;
import site.clikplus.App_AgroRuta.publicaccess.repository.PublicLotTokenRepository;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.service.LotHistoryService;

/**
 * Resuelve un token publico activo y construye la ficha publica del lote (historial, genealogia y, desde ADR-050,
 * etapa, tiempo en mercado, condicion estimada, recorrido reducido y resumen ambiental).
 * <p>
 * Cache en memoria por token durante {@code agroruta.public-traceability.cache-seconds} (30 s por defecto; 0 la
 * desactiva). En cada acierto se vuelve a verificar que el token siga ACTIVE (una consulta por indice unico), de
 * modo que una revocacion se aplica de inmediato. Sin Redis: una sola instancia (ADR-050).
 */
@Service
public class PublicTraceabilityService {

    public static final String NOT_FOUND_CODE = "PUBLIC_TRACEABILITY_NOT_FOUND";
    private static final int MAX_CACHE_ENTRIES = 2_000;

    private final PublicLotTokenRepository tokenRepository;
    private final LotHistoryService historyService;
    private final PublicTraceabilityInsights insights;
    private final Clock clock;
    private final Duration ttl;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    private record Cached(PublicTraceabilityResponse response, Instant expiresAt) {
    }

    public PublicTraceabilityService(PublicLotTokenRepository tokenRepository, LotHistoryService historyService,
            PublicTraceabilityInsights insights, Clock clock,
            @Value("${agroruta.public-traceability.cache-seconds:30}") long cacheSeconds) {
        this.tokenRepository = tokenRepository;
        this.historyService = historyService;
        this.insights = insights;
        this.clock = clock;
        this.ttl = Duration.ofSeconds(Math.max(0, cacheSeconds));
    }

    /**
     * Token inexistente, revocado o con formato invalido responden igual (404) para no revelar
     * informacion sobre tokens validos.
     */
    @Transactional(readOnly = true)
    public PublicTraceabilityResponse findByToken(String token) {
        if (!PublicTokenService.hasValidFormat(token)) {
            throw notFound();
        }
        Instant now = Instant.now(clock);
        Cached hit = cache.get(token);
        if (hit != null && hit.expiresAt().isAfter(now)) {
            if (tokenRepository.existsByTokenAndStatus(token, PublicTokenStatus.ACTIVE)) {
                return hit.response();
            }
            cache.remove(token);
            throw notFound();
        }
        ProductLot lot = tokenRepository.findWithLotByTokenAndStatus(token, PublicTokenStatus.ACTIVE)
                .orElseThrow(PublicTraceabilityService::notFound)
                .getLot();
        PublicTraceabilityResponse response = toPublicResponse(lot);
        if (!ttl.isZero()) {
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.entrySet().removeIf(e -> !e.getValue().expiresAt().isAfter(now));
                if (cache.size() >= MAX_CACHE_ENTRIES) {
                    cache.clear();
                }
            }
            cache.put(token, new Cached(response, now.plus(ttl)));
        }
        return response;
    }

    /** Invalida la cache (p. ej. al revocar un token o en pruebas). */
    public void evict(String token) {
        cache.remove(token);
    }

    private PublicTraceabilityResponse toPublicResponse(ProductLot lot) {
        List<LotHistoryService.HistoryEntry> history = historyService.history(lot, true).stream()
                .filter(e -> e.event().isPublicVisible())
                .toList();
        List<PublicTraceabilityResponse.PublicEvent> events = history.stream()
                .map(e -> toPublicEvent(e.event(), e.lotCode()))
                .toList();

        Instant lastUpdatedAt = lot.getUpdatedAt();
        for (LotHistoryService.HistoryEntry e : history) {
            if (e.event().getRecordedAt().isAfter(lastUpdatedAt)) {
                lastUpdatedAt = e.event().getRecordedAt();
            }
        }

        LotFamily family = historyService.familyOf(lot);
        PublicTraceabilityInsights.Insights extra = insights.compute(lot, family.ancestorsOf(lot));
        return new PublicTraceabilityResponse(
                lot.getCode(),
                new PublicTraceabilityResponse.Product(lot.getProductType(), lot.getVariety()),
                new PublicTraceabilityResponse.Origin(lot.getProducerName(), lot.getLocationDescription()),
                lot.getProductionDate(),
                lot.getHarvestDate(),
                new PublicTraceabilityResponse.Quantity(Quantities.normalize(lot.getQuantity()), lot.getUnit()),
                events,
                lastUpdatedAt,
                publicGenealogy(lot, family),
                lot.getCreatedAt(),
                extra.status(),
                extra.timeSinceRegistration(),
                extra.marketAge(),
                extra.conditionEstimate(),
                extra.route(),
                extra.environment());
    }

    /** Proyeccion publica: sin coordenadas, actor, ids relacionados ni fuente. */
    private static PublicTraceabilityResponse.PublicEvent toPublicEvent(LotEvent e, String lotCode) {
        return new PublicTraceabilityResponse.PublicEvent(
                e.getEventType().name(),
                e.getOccurredAt(),
                description(e.getLocation()),
                e.getDescription(),
                lotCode,
                description(e.getFromLocation()),
                description(e.getToLocation()),
                PUBLIC_TITLE.getOrDefault(e.getEventType().name(), "Evento registrado"));
    }

    /** Titulos para el consumidor (nunca nombres tecnicos internos). */
    static final Map<String, String> PUBLIC_TITLE = Map.ofEntries(
            Map.entry("LOT_REGISTERED", "Lote registrado"),
            Map.entry("PRODUCED", "Producción"),
            Map.entry("HARVESTED", "Cosecha"),
            Map.entry("RECEIVED", "Recepción del lote"),
            Map.entry("DISPATCHED", "Salida hacia el transporte"),
            Map.entry("IN_TRANSIT", "En tránsito"),
            Map.entry("MOVED", "Traslado"),
            Map.entry("DELIVERED", "Entrega en destino"),
            Map.entry("SUBDIVIDED", "División del lote"),
            Map.entry("CREATED_FROM_SUBDIVISION", "Fracción de un lote original"),
            Map.entry("CORRECTION_RECORDED", "Corrección de un registro"),
            Map.entry("TRANSFERRED", "Cambio de propietario"),
            Map.entry("CONSOLIDATED", "Consolidación"));

    private static PublicTraceabilityResponse.Genealogy publicGenealogy(ProductLot lot, LotFamily family) {
        List<ProductLot> ancestors = family.ancestorsOf(lot);
        return new PublicTraceabilityResponse.Genealogy(
                !lot.isOriginal(),
                family.root().getCode(),
                ancestors.isEmpty() ? null : ancestors.get(ancestors.size() - 1).getCode(),
                ancestors.stream().map(ProductLot::getCode).toList(),
                family.childrenOf(lot.getId()).size());
    }

    private static String description(EventLocation location) {
        return location == null ? null : location.description();
    }

    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException(NOT_FOUND_CODE, "No existe informacion publica para el codigo consultado");
    }
}
