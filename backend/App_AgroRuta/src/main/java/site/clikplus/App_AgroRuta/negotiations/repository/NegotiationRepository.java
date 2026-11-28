package site.clikplus.App_AgroRuta.negotiations.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import site.clikplus.App_AgroRuta.negotiations.domain.Negotiation;
import site.clikplus.App_AgroRuta.negotiations.domain.NegotiationStatus;

public interface NegotiationRepository extends JpaRepository<Negotiation, UUID>, JpaSpecificationExecutor<Negotiation> {

    List<Negotiation> findByProductListingIdAndStatusIn(UUID productListingId, Collection<NegotiationStatus> statuses);

    List<Negotiation> findByTransportListingIdAndStatusIn(UUID transportListingId,
            Collection<NegotiationStatus> statuses);
}
