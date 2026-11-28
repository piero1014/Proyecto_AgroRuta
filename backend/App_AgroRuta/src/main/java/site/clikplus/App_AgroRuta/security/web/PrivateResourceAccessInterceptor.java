package site.clikplus.App_AgroRuta.security.web;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.logistics.repository.LogisticsAgreementRepository;
import site.clikplus.App_AgroRuta.marketplace.repository.CommercialAgreementRepository;
import site.clikplus.App_AgroRuta.negotiations.repository.NegotiationRepository;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.repository.TransportOperationRepository;

/**
 * Lecturas privadas (ADR-042). Para un OPERATOR:
 * <ul>
 * <li>los listados de negociaciones, acuerdos y transportes exigen {@code participantId} = el propio;</li>
 * <li>el detalle (y sus subrecursos: GPS, observaciones, entrega, historial) solo lo leen las partes.</li>
 * </ul>
 * ADMIN lee todo; el regulador no llega aqui (solo /reports). Sin autenticacion no se aplica.
 */
@Component
public class PrivateResourceAccessInterceptor implements HandlerInterceptor {

    public static final String SCOPE_CODE = "PARTICIPANT_SCOPE_REQUIRED";
    public static final String NOT_PARTY_CODE = "NOT_A_PARTY";

    private static final String API = "/api/v1/";

    private final CurrentActor currentActor;
    private final Map<String, Function<UUID, Set<UUID>>> partiesByCollection;

    public PrivateResourceAccessInterceptor(CurrentActor currentActor, NegotiationRepository negotiations,
            CommercialAgreementRepository commercial, LogisticsAgreementRepository logistics,
            TransportOperationRepository transports) {
        this.currentActor = currentActor;
        this.partiesByCollection = Map.of(
                "negotiations", id -> negotiations.findById(id)
                        .map(n -> Set.of(n.getRequesterParticipantId(), n.getRecipientParticipantId())).orElse(null),
                "commercial-agreements", id -> commercial.findById(id)
                        .map(a -> Set.of(a.getSellerParticipantId(), a.getBuyerParticipantId())).orElse(null),
                "logistics-agreements", id -> logistics.findById(id)
                        .map(a -> Set.of(a.getCarrierParticipantId(), a.getShipperParticipantId())).orElse(null),
                "transport-operations", id -> transports.findById(id).map(op -> transportParties(op, commercial)).orElse(null));
    }

    /** Transportista, contratante y, si hay acuerdo comercial vinculado, vendedor y comprador (posible receptor). */
    private static Set<UUID> transportParties(TransportOperation op, CommercialAgreementRepository commercial) {
        Set<UUID> parties = new HashSet<>(Set.of(op.getCarrierParticipantId(), op.getShipperParticipantId()));
        if (op.getRelatedCommercialAgreementId() != null) {
            commercial.findById(op.getRelatedCommercialAgreementId()).ifPresent(a -> {
                parties.add(a.getSellerParticipantId());
                parties.add(a.getBuyerParticipantId());
            });
        }
        return parties;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!"GET".equals(request.getMethod())) {
            return true;
        }
        UUID self = currentActor.operatorParticipant().orElse(null);
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (self == null || !path.startsWith(API)) {
            return true;
        }
        String[] segments = path.substring(API.length()).split("/");
        Function<UUID, Set<UUID>> parties = partiesByCollection.get(segments[0]);
        if (parties == null) {
            return true;
        }
        if (segments.length == 1) {
            String scope = request.getParameter("participantId");
            if (scope == null || !scope.equalsIgnoreCase(self.toString())) {
                throw new ForbiddenOperationException(SCOPE_CODE,
                        "Indique participantId igual al participante de la cuenta autenticada");
            }
            return true;
        }
        UUID id;
        try {
            id = UUID.fromString(segments[1]);
        } catch (IllegalArgumentException e) {
            return true; // el controlador responde el error de formato
        }
        Set<UUID> found = parties.apply(id);
        if (found != null && !found.contains(self)) { // inexistente: el controlador responde 404
            throw new ForbiddenOperationException(NOT_PARTY_CODE, "Solo las partes pueden consultar este registro");
        }
        return true;
    }

    @Configuration
    static class Registration implements WebMvcConfigurer {

        private final PrivateResourceAccessInterceptor interceptor;

        Registration(PrivateResourceAccessInterceptor interceptor) {
            this.interceptor = interceptor;
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(interceptor).addPathPatterns("/api/v1/**");
        }
    }
}
