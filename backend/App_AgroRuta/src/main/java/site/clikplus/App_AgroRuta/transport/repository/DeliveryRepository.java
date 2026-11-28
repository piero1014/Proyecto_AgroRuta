package site.clikplus.App_AgroRuta.transport.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import site.clikplus.App_AgroRuta.transport.domain.Delivery;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    Optional<Delivery> findByTransportOperationId(UUID transportOperationId);
}
