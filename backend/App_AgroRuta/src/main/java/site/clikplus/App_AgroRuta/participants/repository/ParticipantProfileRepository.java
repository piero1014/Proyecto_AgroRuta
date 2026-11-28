package site.clikplus.App_AgroRuta.participants.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import site.clikplus.App_AgroRuta.participants.domain.ParticipantProfile;

public interface ParticipantProfileRepository extends JpaRepository<ParticipantProfile, UUID> {

    boolean existsByEmail(String email);

    /** Perfiles que aceptaron aparecer en el mapa y tienen coordenadas (ADR-047). */
    List<ParticipantProfile> findByShowOnMapTrueAndLatitudeIsNotNull();
}
