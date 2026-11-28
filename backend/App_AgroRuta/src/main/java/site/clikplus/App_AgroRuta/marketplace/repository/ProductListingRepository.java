package site.clikplus.App_AgroRuta.marketplace.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import site.clikplus.App_AgroRuta.marketplace.domain.ProductListing;

public interface ProductListingRepository extends JpaRepository<ProductListing, UUID>,
        JpaSpecificationExecutor<ProductListing> {

    /** Bloqueo de escritura: serializa aceptaciones/cancelaciones que comprometen cantidad de la publicacion. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from ProductListing l where l.id = :id")
    Optional<ProductListing> findByIdForUpdate(@Param("id") UUID id);
}
