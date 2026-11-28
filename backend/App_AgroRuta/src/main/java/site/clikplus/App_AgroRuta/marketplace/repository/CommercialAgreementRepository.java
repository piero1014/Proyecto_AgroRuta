package site.clikplus.App_AgroRuta.marketplace.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import site.clikplus.App_AgroRuta.marketplace.domain.CommercialAgreement;

public interface CommercialAgreementRepository extends JpaRepository<CommercialAgreement, UUID>,
        JpaSpecificationExecutor<CommercialAgreement> {

    Optional<CommercialAgreement> findByNegotiationId(UUID negotiationId);

    /** Solo el id de la publicacion, sin cargar la entidad (para bloquear primero la publicacion). */
    @Query("select a.listingId from CommercialAgreement a where a.id = :id")
    Optional<UUID> findListingIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from CommercialAgreement a where a.id = :id")
    Optional<CommercialAgreement> findByIdForUpdate(@Param("id") UUID id);
}
