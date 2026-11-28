package site.clikplus.App_AgroRuta.environment.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalObservation;

public interface EnvironmentalObservationRepository extends JpaRepository<EnvironmentalObservation, UUID>,
        JpaSpecificationExecutor<EnvironmentalObservation> {

    @Query("select o.clientObservationId from EnvironmentalObservation o "
            + "where o.transportOperationId = :operationId and o.clientObservationId in :ids")
    List<UUID> findExistingClientIds(@Param("operationId") UUID operationId, @Param("ids") Collection<UUID> ids);
}
