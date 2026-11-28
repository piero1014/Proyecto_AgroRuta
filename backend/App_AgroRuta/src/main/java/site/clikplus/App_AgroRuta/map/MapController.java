package site.clikplus.App_AgroRuta.map;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.persistence.EntityManager;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.common.commerce.ListingStatus;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantProfile;
import site.clikplus.App_AgroRuta.participants.domain.RegistrationRole;
import site.clikplus.App_AgroRuta.participants.repository.ParticipantProfileRepository;
import site.clikplus.App_AgroRuta.participants.repository.ParticipantRepository;

/**
 * Participantes en el mapa del mercado (ADR-047). Solo quienes aceptaron {@code showOnMap} y tienen coordenadas.
 * Expone nombre, rol, zona, ubicacion redondeada a 3 decimales (~110 m), datos del vehiculo o productos y el
 * numero de publicaciones activas. Nunca documento, telefono ni correo.
 */
@RestController
@RequestMapping("/api/v1/map")
public class MapController {

    public record MapParticipant(
            UUID participantId,
            String displayName,
            RegistrationRole role,
            String locationDescription,
            String operationZone,
            Double latitude,
            Double longitude,
            List<String> mainProducts,
            String vehicleType,
            BigDecimal vehicleCapacity,
            LotUnit vehicleCapacityUnit,
            long activeListings) {
    }

    private final ParticipantProfileRepository profiles;
    private final ParticipantRepository participants;
    private final EntityManager em;

    public MapController(ParticipantProfileRepository profiles, ParticipantRepository participants, EntityManager em) {
        this.profiles = profiles;
        this.participants = participants;
        this.em = em;
    }

    static Double round3(Double v) {
        return v == null ? null : BigDecimal.valueOf(v).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    @GetMapping("/participants")
    @Transactional(readOnly = true)
    public List<MapParticipant> participants(@RequestParam(required = false) RegistrationRole role) {
        List<ParticipantProfile> visible = profiles.findByShowOnMapTrueAndLatitudeIsNotNull().stream()
                .filter(p -> role == null || p.getRegistrationRole() == role).toList();
        if (visible.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = visible.stream().map(ParticipantProfile::getParticipantId).toList();
        Map<UUID, Participant> byId = new HashMap<>();
        participants.findAllById(ids).forEach(p -> byId.put(p.getId(), p));
        Map<UUID, Long> active = new HashMap<>();
        for (String entity : List.of("ProductListing", "TransportListing")) {
            em.createQuery("select l.participantId, count(l) from " + entity
                    + " l where l.status = :s and l.participantId in :ids group by l.participantId", Object[].class)
                    .setParameter("s", ListingStatus.ACTIVE).setParameter("ids", ids).getResultList()
                    .forEach(r -> active.merge((UUID) r[0], (Long) r[1], Long::sum));
        }
        return visible.stream().filter(p -> byId.containsKey(p.getParticipantId()) && byId.get(p.getParticipantId()).isActive())
                .map(p -> new MapParticipant(p.getParticipantId(), byId.get(p.getParticipantId()).getDisplayName(),
                        p.getRegistrationRole(), p.getLocationDescription(), p.getOperationZone(), round3(p.getLatitude()),
                        round3(p.getLongitude()), p.getMainProducts(), p.getVehicleType(), p.getVehicleCapacity(),
                        p.getVehicleCapacityUnit(), active.getOrDefault(p.getParticipantId(), 0L)))
                .toList();
    }
}
