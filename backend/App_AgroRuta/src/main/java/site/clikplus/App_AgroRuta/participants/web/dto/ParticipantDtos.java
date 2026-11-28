package site.clikplus.App_AgroRuta.participants.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantStatus;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantType;

/** DTO del modulo de participantes (contracts/domain-contracts.md §8). */
public final class ParticipantDtos {

    private ParticipantDtos() {
    }

    /**
     * Cuerpo de POST /api/v1/participants. {@code capabilities} se suma a las capacidades por defecto del tipo.
     */
    public record CreateParticipantRequest(
            @NotBlank @Size(max = 150) String displayName,
            @NotNull ParticipantType participantType,
            Set<@NotNull ParticipantCapability> capabilities) {
    }

    public record ParticipantResponse(
            UUID id,
            String displayName,
            ParticipantType participantType,
            List<ParticipantCapability> capabilities,
            ParticipantStatus status,
            Instant registeredAt) {

        public static ParticipantResponse of(Participant p) {
            return new ParticipantResponse(p.getId(), p.getDisplayName(), p.getParticipantType(),
                    p.getCapabilities().stream().sorted().toList(), p.getStatus(), p.getRegisteredAt());
        }
    }

    /** Referencia a una parte de una operacion: quien y con que capacidad actua. */
    public record PartyRef(UUID participantId, ParticipantCapability capability) {
    }
}
