package site.clikplus.App_AgroRuta.marketplace.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.common.commerce.PriceMode;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationResponse;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;

/** DTO del marketplace de productos (contracts/domain-contracts.md §5). */
public final class ProductListingDtos {

    private ProductListingDtos() {
    }

    private static final String CODE = "^[A-Z][A-Z0-9_]*$";
    private static final String CODE_MSG = "debe ser un codigo en mayusculas, p. ej. AVOCADO";

    public record OfferItemRequest(
            @NotNull UUID lotId,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit) {
    }

    /** POST /api/v1/offers */
    public record CreateProductOfferRequest(
            @NotNull UUID sellerParticipantId,
            @NotNull ParticipantCapability actingCapability,
            @NotBlank @Size(max = 50) @Pattern(regexp = CODE, message = CODE_MSG) String productType,
            @Size(max = 50) @Pattern(regexp = CODE, message = CODE_MSG) String variety,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit,
            @Size(max = 100) String qualityGrade,
            @Size(max = 50) List<@NotNull @Valid OfferItemRequest> items,
            @NotNull PriceMode priceMode,
            @Positive @Digits(integer = 10, fraction = 4) BigDecimal unitPrice,
            Currency currency,
            @NotNull @Valid LocationRequest pickupLocation,
            @NotNull LocalDate availableFrom,
            @Size(max = 1000) String deliveryTerms) {
    }

    /** POST /api/v1/purchase-requests */
    public record CreatePurchaseRequestRequest(
            @NotNull UUID buyerParticipantId,
            @NotNull ParticipantCapability actingCapability,
            @NotBlank @Size(max = 50) @Pattern(regexp = CODE, message = CODE_MSG) String productType,
            @Size(max = 50) @Pattern(regexp = CODE, message = CODE_MSG) String variety,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal requestedQuantity,
            @NotNull LotUnit unit,
            @Size(max = 100) String qualityRequirements,
            @NotNull @Valid LocationRequest deliveryLocation,
            @NotNull LocalDate requiredAt,
            @Positive @Digits(integer = 10, fraction = 4) BigDecimal targetPrice,
            Currency currency,
            @Size(max = 1000) String terms) {
    }

    /** Accion de quien publico o de una parte (cerrar publicacion, cancelar acuerdo...). */
    public record ParticipantActionRequest(@NotNull UUID participantId, @Size(max = 500) String reason) {
    }

    public record OfferItemResponse(UUID lotId, String lotCode, UUID rootLotId, BigDecimal quantity,
            BigDecimal committedQuantity, LotUnit unit) {
    }

    public record ProductOfferResponse(
            UUID id,
            ProductListingType listingType,
            UUID sellerParticipantId,
            ParticipantCapability actingCapability,
            String productType,
            String variety,
            BigDecimal quantity,
            BigDecimal committedQuantity,
            BigDecimal availableQuantity,
            LotUnit unit,
            String qualityGrade,
            List<OfferItemResponse> items,
            PriceMode priceMode,
            BigDecimal unitPrice,
            Currency currency,
            LocationResponse pickupLocation,
            LocalDate availableFrom,
            String deliveryTerms,
            ListingStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt) {
    }

    public record PurchaseRequestResponse(
            UUID id,
            ProductListingType listingType,
            UUID buyerParticipantId,
            ParticipantCapability actingCapability,
            String productType,
            String variety,
            BigDecimal requestedQuantity,
            BigDecimal committedQuantity,
            BigDecimal availableQuantity,
            LotUnit unit,
            String qualityRequirements,
            LocationResponse deliveryLocation,
            LocalDate requiredAt,
            BigDecimal targetPrice,
            Currency currency,
            String terms,
            ListingStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant closedAt) {
    }

    /** Elemento de GET /api/v1/product-listings (busqueda combinada de ofertas y demandas). */
    public record ProductListingSummary(
            UUID id,
            ProductListingType listingType,
            UUID participantId,
            ParticipantCapability actingCapability,
            String productType,
            String variety,
            BigDecimal quantity,
            BigDecimal availableQuantity,
            LotUnit unit,
            String quality,
            String locationDescription,
            LocalDate availableFrom,
            LocalDate requiredAt,
            PriceMode priceMode,
            BigDecimal price,
            Currency currency,
            int lotCount,
            ListingStatus status,
            Instant createdAt,
            /** (Sprint 7, aditivo) Coordenadas de recojo (oferta) o entrega (demanda), si se registraron. */
            Double latitude,
            Double longitude) {
    }
}
