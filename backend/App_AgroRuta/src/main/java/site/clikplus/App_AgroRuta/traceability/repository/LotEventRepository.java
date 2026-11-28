package site.clikplus.App_AgroRuta.traceability.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;

public interface LotEventRepository extends JpaRepository<LotEvent, UUID> {

    /** Historial cronologico: por fecha del hecho y, ante empate, por fecha de registro. */
    List<LotEvent> findByLotIdOrderByOccurredAtAscRecordedAtAsc(UUID lotId);

    List<LotEvent> findByLotIdAndEventTypeOrderByOccurredAtAscRecordedAtAsc(UUID lotId, LotEventType eventType);

    Optional<LotEvent> findFirstByLotIdAndEventType(UUID lotId, LotEventType eventType);

    Optional<LotEvent> findByIdAndLotId(UUID id, UUID lotId);
}
