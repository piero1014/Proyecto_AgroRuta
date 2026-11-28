package site.clikplus.App_AgroRuta.negotiations.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import site.clikplus.App_AgroRuta.common.commerce.Currency;
import site.clikplus.App_AgroRuta.common.commerce.PricingBasis;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/** Valores ya validados de una propuesta. */
public record ProposalTerms(UUID proposedBy, BigDecimal quantity, LotUnit unit, BigDecimal unitPrice,
        PricingBasis pricingBasis, Currency currency, String message, Instant expiresAt) {
}
