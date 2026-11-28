package site.clikplus.App_AgroRuta.logistics.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import site.clikplus.App_AgroRuta.logistics.domain.TransportListing;

public interface TransportListingRepository extends JpaRepository<TransportListing, UUID>,
        JpaSpecificationExecutor<TransportListing> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from TransportListing l where l.id = :id")
    Optional<TransportListing> findByIdForUpdate(@Param("id") UUID id);
}
