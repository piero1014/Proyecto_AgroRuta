package site.clikplus.App_AgroRuta.transport.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import site.clikplus.App_AgroRuta.transport.domain.TransportOperation;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;

public interface TransportOperationRepository extends JpaRepository<TransportOperation, UUID>,
        JpaSpecificationExecutor<TransportOperation> {

    List<TransportOperation> findByLogisticsAgreementIdAndStatusNot(UUID logisticsAgreementId,
            TransportOperationStatus status);

    /** Cantidad de un lote que ya esta asignada a otras operaciones que retienen carga. */
    @Query("select coalesce(sum(l.quantity), 0) from TransportOperationLot l "
            + "where l.lotId = :lotId and l.operation.status in :statuses and l.operation.id <> :excludeOperationId")
    BigDecimal sumLotQuantityInOtherOperations(@Param("lotId") UUID lotId,
            @Param("statuses") Collection<TransportOperationStatus> statuses,
            @Param("excludeOperationId") UUID excludeOperationId);
}
