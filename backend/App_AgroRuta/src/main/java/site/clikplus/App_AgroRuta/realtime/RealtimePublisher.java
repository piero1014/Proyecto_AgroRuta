package site.clikplus.App_AgroRuta.realtime;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.TransportListingSummary;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.web.dto.ProductListingDtos.ProductListingSummary;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.NegotiationResponse;
import site.clikplus.App_AgroRuta.negotiations.web.dto.NegotiationDtos.ProposalResponse;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;
import site.clikplus.App_AgroRuta.transport.web.dto.TransportOperationDtos.TransportOperationResponse;

/**
 * Distribuye eventos por STOMP (ADR-046). Regla: REST persiste, WebSocket solo avisa. Se invoca desde los
 * controladores DESPUES de que el servicio transaccional retorno (la transaccion ya se confirmo).
 * <ul>
 * <li>Mercado (datos publicos del marketplace): {@code /topic/market/{offers|purchase-requests|transport-requests|transport-offers}}.</li>
 * <li>Privado (negociaciones y transporte): {@code /user/queue/events}, solo a las cuentas de los participantes que
 * son parte.</li>
 * </ul>
 * Un fallo al notificar nunca revierte ni hace fallar la operacion: el cliente siempre puede consultar por REST.
 */
@Component
public class RealtimePublisher {

    public static final String USER_QUEUE = "/queue/events";
    public static final String MARKET_TOPIC = "/topic/market/";
    /** Avisos minimos para los paneles web de ADMIN y REGULATOR (ADR-048): sin payload de negocio. */
    public static final String OVERSIGHT_TOPIC = "/topic/oversight/activity";

    private static final Logger log = LoggerFactory.getLogger(RealtimePublisher.class);

    private final SimpMessagingTemplate template;
    private final UserAccountRepository users;
    private final CommercialAgreementRepository commercial;

    public RealtimePublisher(SimpMessagingTemplate template, UserAccountRepository users,
            CommercialAgreementRepository commercial) {
        this.template = template;
        this.users = users;
        this.commercial = commercial;
    }

    // ------------------------------------------------------------------ mercado (publico)

    public void productListing(String eventType, ProductListingSummary s) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("listingId", s.id());
        p.put("listingType", s.listingType());
        p.put("participantId", s.participantId());
        p.put("actingCapability", s.actingCapability());
        p.put("productType", s.productType());
        p.put("variety", s.variety());
        p.put("quantity", s.quantity());
        p.put("availableQuantity", s.availableQuantity());
        p.put("unit", s.unit());
        p.put("quality", s.quality());
        p.put("locationDescription", s.locationDescription());
        p.put("latitude", s.latitude());
        p.put("longitude", s.longitude());
        p.put("price", s.price());
        p.put("currency", s.currency());
        p.put("date", String.valueOf(s.availableFrom() != null ? s.availableFrom() : s.requiredAt()));
        p.put("status", s.status());
        String topic = switch (s.listingType()) {
            case OFFER -> "offers";
            case PURCHASE_REQUEST -> "purchase-requests";
        };
        send(MARKET_TOPIC + topic, RealtimeEvent.of(eventType, s.id(), s.participantId(), p));
    }

    public void transportListing(String eventType, TransportListingSummary s) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("listingId", s.id());
        p.put("listingType", s.listingType());
        p.put("participantId", s.participantId());
        p.put("cargoDescription", s.cargoDescription());
        p.put("vehicleType", s.vehicleType());
        p.put("quantity", s.quantity());
        p.put("unit", s.unit());
        p.put("originDescription", s.originDescription());
        p.put("destinationDescription", s.destinationDescription());
        p.put("latitude", s.latitude());
        p.put("longitude", s.longitude());
        p.put("price", s.price());
        p.put("pricingBasis", s.pricingBasis());
        p.put("currency", s.currency());
        p.put("date", String.valueOf(s.requiredDate() != null ? s.requiredDate() : s.availableFrom()));
        p.put("status", s.status());
        String topic = switch (s.listingType()) {
            case TRANSPORT_REQUEST -> "transport-requests";
            case TRANSPORT_OFFER -> "transport-offers";
        };
        send(MARKET_TOPIC + topic, RealtimeEvent.of(eventType, s.id(), s.participantId(), p));
    }

    // ------------------------------------------------------------------ privado

    /** negotiation.created | counteroffered | accepted | rejected | cancelled → solo a las dos partes. */
    public void negotiation(String eventType, NegotiationResponse n, UUID actor) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("negotiationId", n.id());
        p.put("market", n.market());
        p.put("listingId", n.listingId());
        p.put("status", n.effectiveStatus());
        p.put("awaitingResponseFrom", n.awaitingResponseFrom());
        List<ProposalResponse> proposals = n.proposals();
        if (proposals != null && !proposals.isEmpty()) {
            ProposalResponse last = proposals.get(proposals.size() - 1);
            p.put("quantity", last.quantity());
            p.put("unit", last.unit());
            p.put("unitPrice", last.unitPrice());
            p.put("pricingBasis", last.pricingBasis());
            p.put("currency", last.currency());
            p.put("totalAmount", last.totalAmount());
        }
        p.put("commercialAgreementId", n.commercialAgreementId());
        p.put("logisticsAgreementId", n.logisticsAgreementId());
        toParticipants(Set.of(n.requester().participantId(), n.recipient().participantId()),
                RealtimeEvent.of(eventType, n.id(), actor, p));
    }

    /** transport.status.changed → transportista, contratante y, si hay acuerdo comercial, vendedor y comprador. */
    public void transportOperation(TransportOperationResponse op, UUID actor) {
        Set<UUID> parties = new LinkedHashSet<>(List.of(op.carrierParticipantId(), op.shipperParticipantId()));
        if (op.relatedCommercialAgreementId() != null) {
            commercial.findById(op.relatedCommercialAgreementId()).ifPresent(a -> {
                parties.add(a.getSellerParticipantId());
                parties.add(a.getBuyerParticipantId());
            });
        }
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("operationId", op.id());
        p.put("logisticsAgreementId", op.logisticsAgreementId());
        p.put("status", op.status());
        p.put("cargoDescription", op.cargoDescription());
        toParticipants(parties, RealtimeEvent.of("transport.status.changed", op.id(), actor, p));
    }

    private void toParticipants(Collection<UUID> participantIds, RealtimeEvent event) {
        oversight(event);
        try {
            for (UUID pid : new LinkedHashSet<>(participantIds)) {
                for (UserAccount u : users.findByParticipantId(pid)) {
                    if (u.isActive()) {
                        template.convertAndSendToUser(u.getUsername(), USER_QUEUE, event);
                    }
                }
            }
        } catch (RuntimeException e) {
            log.warn("No se pudo notificar {} ({}): {}", event.eventType(), event.entityId(), e.toString());
        }
    }

    /**
     * Copia minima para la supervision web: tipo, entidad, actor e instante, con payload vacio (sin precios ni
     * cantidades negociadas). El panel solo la usa para saber que debe recargar sus agregados por REST.
     */
    private void oversight(RealtimeEvent event) {
        try {
            template.convertAndSend(OVERSIGHT_TOPIC, RealtimeEvent.of(event.eventType(), event.entityId(),
                    event.actorParticipantId(), Map.of()));
        } catch (RuntimeException e) {
            log.warn("No se pudo publicar {} en {}: {}", event.eventType(), OVERSIGHT_TOPIC, e.toString());
        }
    }

    private void send(String destination, RealtimeEvent event) {
        oversight(event);
        try {
            template.convertAndSend(destination, event);
        } catch (RuntimeException e) {
            log.warn("No se pudo publicar {} en {}: {}", event.eventType(), destination, e.toString());
        }
    }
}
