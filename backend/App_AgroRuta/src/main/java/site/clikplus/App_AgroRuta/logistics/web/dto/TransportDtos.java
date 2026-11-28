package site.clikplus.App_AgroRuta.logistics.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListingType;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.PartyRef;

/** DTO del marketplace de transporte (contracts/domain-contracts.md §9). */
public final class TransportDtos {

    private TransportDtos() {
    }

    private static final String CODE = "^[A-Z][A-Z0-9_]*$";
    private static final String CODE_MSG = "debe ser un codigo en mayusculas, p. ej. REFRIGERATED_TRUCK";

    /** POST /api/v1/transport-offers */
    public record CreateTransportOfferRequest(
            @NotNull UUID carrierParticipantId,
            @NotBlank @Size(max = 50) @Pattern(regexp = CODE, message = CODE_MSG) String vehicleType,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal capacityQuantity,
            @NotNull LotUnit capacityUnit,
            @NotNull @Valid LocationRequest operatingZone,
            @Size(max = 500) String routesDescription,
            @NotNull LocalDate availableFrom,
            LocalDate availableUntil,
            @NotNull Boolean refrigerated,
            @NotNull PriceMode priceMode,
            @Positive @Digits(integer = 10, fraction = 4) BigDecimal rate,
            PricingBasis pricingBasis,
            Currency currency,
            @Size(max = 1000) String terms) {
    }

    /** POST /api/v1/transport-requests */
    public record CreateTransportRequestRequest(
            @NotNull UUID requesterParticipantId,
            @NotNull ParticipantCapability actingCapability,
            @NotBlank @Size(max = 200) String cargoDescription,
            @Size(max = 50) @Pattern(regexp = CODE, message = "debe ser un codigo en mayusculas, p. ej. AVOCADO") String productType,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit,
            @NotNull @Valid LocationRequest pickupLocation,
            @NotNull @Valid LocationRequest deliveryLocation,
            @NotNull LocalDate requiredDate,
            @NotNull Boolean refrigerationRequired,
            @Size(max = 1000) String specialRequirements,
            @Positive @Digits(integer = 10, fraction = 4) BigDecimal targetPrice,
            PricingBasis pricingBasis,
            Currency currency,
            UUID relatedCommercialAgreementId) {
    }

    public record TransportOfferResponse(
            UUID id,
            TransportListingType listingType,
            UUID carrierParticipantId,
            String vehicleType,
            BigDecimal capacityQuantity,
            LotUnit capacityUnit,
            LocationResponse operatingZone,
            String routesDescription,
            LocalDate availableFrom,
            LocalDate availableUntil,
            boolean refrigerated,
            PriceMode priceMode,
            BigDecimal rate,
            PricingBasis pricingBasis,
            Currency currency,
            String terms,
            ListingStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt) {
    }

    public record TransportRequestResponse(
            UUID id,
            TransportListingType listingType,
            UUID requesterParticipantId,
            ParticipantCapability actingCapability,
            String cargoDescription,
            String productType,
            BigDecimal quantity,
            LotUnit unit,
            LocationResponse pickupLocation,
            LocationResponse deliveryLocation,
            LocalDate requiredDate,
            boolean refrigerationRequired,
            String specialRequirements,
            BigDecimal targetPrice,
            PricingBasis pricingBasis,
            Currency currency,
            UUID relatedCommercialAgreementId,
            ListingStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt) {
    }

    /** Elemento de GET /api/v1/transport-listings. */
    public record TransportListingSummary(
            UUID id,
            TransportListingType listingType,
            UUID participantId,
            ParticipantCapability actingCapability,
            String vehicleType,
            String cargoDescription,
            BigDecimal quantity,
            LotUnit unit,
            String originDescription,
            String destinationDescription,
            LocalDate availableFrom,
            LocalDate requiredDate,
            boolean refrigeration,
            BigDecimal price,
            PricingBasis pricingBasis,
            Currency currency,
            ListingStatus status,
            Instant createdAt,
            /** (Sprint 7, aditivo) Coordenadas del origen (recojo o zona de operacion), si se registraron. */
            Double latitude,
            Double longitude) {
    }

    public record LogisticsAgreementResponse(
            UUID id,
            UUID negotiationId,
            UUID transportListingId,
            TransportListingType listingType,
            PartyRef carrier,
            PartyRef shipper,
            String cargoDescription,
            BigDecimal quantity,
            LotUnit unit,
            String pickupLocationDescription,
            String deliveryLocationDescription,
            LocalDate serviceDate,
            boolean refrigerationRequired,
            BigDecimal unitPrice,
            PricingBasis pricingBasis,
            Currency currency,
            BigDecimal totalAmount,
            String terms,
            UUID relatedCommercialAgreementId,
            AgreementStatus status,
            Instant acceptedAt,
            Instant cancelledAt,
            String cancelReason) {

        public static LogisticsAgreementResponse of(LogisticsAgreement a) {
            return new LogisticsAgreementResponse(a.getId(), a.getNegotiationId(), a.getTransportListingId(),
                    a.getListingType(), new PartyRef(a.getCarrierParticipantId(), ParticipantCapability.CARRIER),
                    new PartyRef(a.getShipperParticipantId(), a.getShipperCapability()), a.getCargoDescription(),
                    Quantities.normalize(a.getQuantity()), a.getUnit(), a.getPickupLocationDescription(),
                    a.getDeliveryLocationDescription(), a.getServiceDate(), a.isRefrigerationRequired(),
                    a.getUnitPrice(), a.getPricingBasis(), a.getCurrency(), a.getTotalAmount(), a.getTerms(),
                    a.getRelatedCommercialAgreementId(), a.getStatus(), a.getAcceptedAt(), a.getCancelledAt(),
                    a.getCancelReason());
        }
    }
}
