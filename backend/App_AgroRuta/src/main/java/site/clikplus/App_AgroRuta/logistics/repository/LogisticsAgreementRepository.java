package site.clikplus.App_AgroRuta.logistics.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import site.clikplus.App_AgroRuta.logistics.domain.LogisticsAgreement;

public interface LogisticsAgreementRepository extends JpaRepository<LogisticsAgreement, UUID>,
        JpaSpecificationExecutor<LogisticsAgreement> {

    Optional<LogisticsAgreement> findByNegotiationId(UUID negotiationId);

    @Query("select a.transportListingId from LogisticsAgreement a where a.id = :id")
    Optional<UUID> findListingIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LogisticsAgreement a where a.id = :id")
    Optional<LogisticsAgreement> findByIdForUpdate(@Param("id") UUID id);
}
