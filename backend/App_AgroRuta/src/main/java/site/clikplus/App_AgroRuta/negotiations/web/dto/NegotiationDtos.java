package site.clikplus.App_AgroRuta.negotiations.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.logistics.web.dto.TransportDtos.LogisticsAgreementResponse;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.marketplace.web.dto.AgreementDtos.CommercialAgreementResponse;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationMarket;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationProposal;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.PartyRef;

/** DTO de negociaciones (contracts/domain-contracts.md §10). */
public final class NegotiationDtos {

    private NegotiationDtos() {
    }

    /** POST /api/v1/product-listings/{id}/negotiations: cotizacion inicial sobre una oferta o demanda. */
    public record OpenProductNegotiationRequest(
            @NotNull UUID participantId,
            @NotNull ParticipantCapability actingCapability,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit,
            @NotNull @Positive @Digits(integer = 10, fraction = 4) BigDecimal unitPrice,
            @NotNull Currency currency,
            @Size(max = 1000) String message,
            OffsetDateTime expiresAt) {
    }

    /**
     * POST /api/v1/transport-listings/{id}/negotiations. Sobre una TRANSPORT_OFFER, quien contrata debe indicar
     * cargoDescription, pickupLocationDescription, deliveryLocationDescription y serviceDate. Sobre una
     * TRANSPORT_REQUEST esos datos se toman de la solicitud y se ignoran si se envian.
     */
    public record OpenTransportNegotiationRequest(
            @NotNull UUID participantId,
            @NotNull ParticipantCapability actingCapability,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit,
            @NotNull @Positive @Digits(integer = 10, fraction = 4) BigDecimal unitPrice,
            @NotNull PricingBasis pricingBasis,
            @NotNull Currency currency,
            @Size(max = 1000) String message,
            OffsetDateTime expiresAt,
            @Size(max = 200) String cargoDescription,
            @Size(max = 255) String pickupLocationDescription,
            @Size(max = 255) String deliveryLocationDescription,
            LocalDate serviceDate) {
    }

    /** POST /api/v1/negotiations/{id}/counteroffers. Los campos omitidos conservan el valor de la propuesta anterior. */
    public record CounterofferRequest(
            @NotNull UUID participantId,
            @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            LotUnit unit,
            @Positive @Digits(integer = 10, fraction = 4) BigDecimal unitPrice,
            PricingBasis pricingBasis,
            Currency currency,
            @Size(max = 1000) String message,
            OffsetDateTime expiresAt) {
    }

    /** accept / reject / cancel. */
    public record NegotiationActionRequest(@NotNull UUID participantId, @Size(max = 500) String reason) {
    }

    public record ProposalResponse(
            UUID id,
            int sequenceNumber,
            UUID proposedByParticipantId,
            BigDecimal quantity,
            LotUnit unit,
            BigDecimal unitPrice,
            PricingBasis pricingBasis,
            Currency currency,
            BigDecimal totalAmount,
            String message,
            Instant expiresAt,
            Instant createdAt) {

        public static ProposalResponse of(NegotiationProposal p) {
            return new ProposalResponse(p.getId(), p.getSequenceNumber(), p.getProposedByParticipantId(),
                    Quantities.normalize(p.getQuantity()), p.getUnit(), p.getUnitPrice(), p.getPricingBasis(),
                    p.getCurrency(), p.getTotalAmount(), p.getMessage(), p.getExpiresAt(), p.getCreatedAt());
        }
    }

    public record TransportDetails(String cargoDescription, String pickupLocationDescription,
            String deliveryLocationDescription, LocalDate serviceDate) {
    }

    /**
     * @param status               estado persistido
     * @param effectiveStatus      igual a status, salvo que la negociacion este abierta y su ultima propuesta haya
     *                             vencido: entonces EXPIRED (se persiste en la siguiente accion)
     * @param awaitingResponseFrom participante al que le toca responder; null si la negociacion termino
     */
    public record NegotiationResponse(
            UUID id,
            NegotiationMarket market,
            UUID listingId,
            PartyRef requester,
            PartyRef recipient,
            NegotiationStatus status,
            NegotiationStatus effectiveStatus,
            UUID awaitingResponseFrom,
            TransportDetails transportDetails,
            List<ProposalResponse> proposals,
            UUID acceptedProposalId,
            UUID commercialAgreementId,
            UUID logisticsAgreementId,
            String closeReason,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt) {
    }

    /** Respuesta de aceptar: la negociacion cerrada y el acuerdo creado (comercial o logistico). */
    public record AcceptanceResponse(NegotiationResponse negotiation, CommercialAgreementResponse commercialAgreement,
            LogisticsAgreementResponse logisticsAgreement) {
    }
}
