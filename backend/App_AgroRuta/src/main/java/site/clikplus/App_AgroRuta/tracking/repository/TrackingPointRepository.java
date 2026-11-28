package site.clikplus.App_AgroRuta.tracking.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import site.clikplus.App_AgroRuta.tracking.domain.TrackingPoint;

public interface TrackingPointRepository extends JpaRepository<TrackingPoint, UUID>,
        JpaSpecificationExecutor<TrackingPoint> {

    @Query("select p.clientPointId from TrackingPoint p "
            + "where p.transportOperationId = :operationId and p.clientPointId in :ids")
    List<UUID> findExistingClientIds(@Param("operationId") UUID operationId, @Param("ids") Collection<UUID> ids);

    /** Ultima posicion por instante de captura (no por orden de llegada). */
    Optional<TrackingPoint> findFirstByTransportOperationIdOrderByCapturedAtDescReceivedAtDesc(UUID operationId);

    long countByTransportOperationId(UUID operationId);
}
