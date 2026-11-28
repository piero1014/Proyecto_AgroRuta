package site.clikplus.App_AgroRuta.participants.domain;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

/**
 * Actor comercial (persona u organizacion). Los contactos y documentos, si existen, estan en
 * {@link ParticipantProfile} (privado, ADR-044).
 */
@Entity
@Table(name = "participants")
public class Participant {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Enumerated(EnumType.STRING)
    @Column(name = "participant_type", nullable = false, length = 20)
    private ParticipantType participantType;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "participant_capabilities", joinColumns = @JoinColumn(name = "participant_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "capability", length = 20)
    private Set<ParticipantCapability> capabilities = EnumSet.noneOf(ParticipantCapability.class);

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ParticipantStatus status;

    @Column(name = "registered_at", nullable = false)
    private Instant registeredAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Participant() {
        // JPA
    }

    public Participant(String displayName, ParticipantType type, Set<ParticipantCapability> extraCapabilities,
            Instant registeredAt) {
        this.displayName = displayName;
        this.participantType = type;
        this.capabilities = type.defaultCapabilities();
        if (extraCapabilities != null) {
            this.capabilities.addAll(extraCapabilities);
        }
        this.status = ParticipantStatus.ACTIVE;
        this.registeredAt = registeredAt;
        this.updatedAt = registeredAt;
    }

    /** Cambio de nombre desde el perfil propio (ADR-044). No altera tipo, capacidades ni historial. */
    public void rename(String newDisplayName, Instant now) {
        this.displayName = newDisplayName;
        this.updatedAt = now;
    }

    public boolean hasCapability(ParticipantCapability capability) {
        return capabilities.contains(capability);
    }

    public boolean isActive() {
        return status == ParticipantStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ParticipantType getParticipantType() {
        return participantType;
    }

    public Set<ParticipantCapability> getCapabilities() {
        return EnumSet.copyOf(capabilities.isEmpty() ? EnumSet.noneOf(ParticipantCapability.class) : capabilities);
    }

    public ParticipantStatus getStatus() {
        return status;
    }

    public Instant getRegisteredAt() {
        return registeredAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
