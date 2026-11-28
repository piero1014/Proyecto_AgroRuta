package site.clikplus.App_AgroRuta.marketplace.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import site.clikplus.App_AgroRuta.common.commerce.AgreementStatus;
import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListingType;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.PartyRef;

/** DTO de acuerdos comerciales (contracts/domain-contracts.md §10). */
public final class AgreementDtos {

    private AgreementDtos() {
    }

    public record AgreementLotResponse(UUID lotId, String lotCode, UUID rootLotId, BigDecimal quantity, LotUnit unit) {
    }

    public record CommercialAgreementResponse(
            UUID id,
            UUID negotiationId,
            UUID listingId,
            ProductListingType listingType,
            PartyRef seller,
            PartyRef buyer,
            String productType,
            String variety,
            BigDecimal quantity,
            LotUnit unit,
            BigDecimal unitPrice,
            Currency currency,
            BigDecimal totalAmount,
            String terms,
            List<AgreementLotResponse> lots,
            AgreementStatus status,
            Instant acceptedAt,
            Instant cancelledAt,
            String cancelReason) {

        public static CommercialAgreementResponse of(CommercialAgreement a) {
            return new CommercialAgreementResponse(a.getId(), a.getNegotiationId(), a.getListingId(),
                    a.getListingType(), new PartyRef(a.getSellerParticipantId(), a.getSellerCapability()),
                    new PartyRef(a.getBuyerParticipantId(), a.getBuyerCapability()), a.getProductType(),
                    a.getVariety(), Quantities.normalize(a.getQuantity()), a.getUnit(), a.getUnitPrice(),
                    a.getCurrency(), a.getTotalAmount(), a.getTerms(),
                    a.getLots().stream().map(l -> new AgreementLotResponse(l.getLotId(), l.getLotCode(),
                            l.getRootLotId(), Quantities.normalize(l.getQuantity()), l.getUnit())).toList(),
                    a.getStatus(), a.getAcceptedAt(), a.getCancelledAt(), a.getCancelReason());
        }
    }
}
