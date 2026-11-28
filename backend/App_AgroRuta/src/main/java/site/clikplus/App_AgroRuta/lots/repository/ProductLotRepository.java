package site.clikplus.App_AgroRuta.lots.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;

public interface ProductLotRepository extends JpaRepository<ProductLot, UUID> {

    /** Siguiente valor de la secuencia usada para el codigo legible (seguro ante concurrencia). */
    @Query(value = "SELECT nextval('lot_code_seq')", nativeQuery = true)
    Long nextCodeSequence();

    /**
     * Carga el lote con bloqueo de escritura (SELECT ... FOR UPDATE) para serializar divisiones
     * concurrentes del mismo lote y evitar asignar dos veces la misma cantidad.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from ProductLot l where l.id = :id")
    Optional<ProductLot> findByIdForUpdate(@Param("id") UUID id);

    /** Todos los lotes de una misma genealogia (lote original y descendientes de cualquier nivel). */
    List<ProductLot> findByRootLotIdOrderByCreatedAtAscCodeAsc(UUID rootLotId);
}
