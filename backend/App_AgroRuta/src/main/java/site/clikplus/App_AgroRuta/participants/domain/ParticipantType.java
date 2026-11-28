package site.clikplus.App_AgroRuta.participants.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Tipo principal del participante (PRODUCTOR, INTERMEDIARIO, TRANSPORTISTA). El tipo solo define las
 * capacidades por defecto: un transportista puede ademas comprar/vender si se le agregan esas capacidades.
 */
public enum ParticipantType {
    PRODUCER(EnumSet.of(ParticipantCapability.PRODUCER, ParticipantCapability.SELLER)),
    INTERMEDIARY(EnumSet.of(ParticipantCapability.INTERMEDIARY, ParticipantCapability.COLLECTOR,
            ParticipantCapability.BUYER, ParticipantCapability.SELLER)),
    CARRIER(EnumSet.of(ParticipantCapability.CARRIER));

    private final Set<ParticipantCapability> defaultCapabilities;

    ParticipantType(Set<ParticipantCapability> defaults) {
        this.defaultCapabilities = defaults;
    }

    public Set<ParticipantCapability> defaultCapabilities() {
        return EnumSet.copyOf(defaultCapabilities);
    }
}
