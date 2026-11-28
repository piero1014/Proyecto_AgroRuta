package site.clikplus.App_AgroRuta.participants.domain;

/**
 * Rol elegido al registrarse desde la app (ADR-044). Solo determina el tipo principal del participante y, por
 * tanto, sus capacidades por defecto; las operaciones siguen declarando la capacidad con la que actuan.
 */
public enum RegistrationRole {
    /** Productor: PRODUCER + SELLER. */
    PRODUCER(ParticipantType.PRODUCER),
    /** Transportista: CARRIER. */
    CARRIER(ParticipantType.CARRIER),
    /** Acopiador: INTERMEDIARY + COLLECTOR + BUYER + SELLER. */
    COLLECTOR(ParticipantType.INTERMEDIARY);

    private final ParticipantType participantType;

    RegistrationRole(ParticipantType participantType) {
        this.participantType = participantType;
    }

    public ParticipantType participantType() {
        return participantType;
    }
}
