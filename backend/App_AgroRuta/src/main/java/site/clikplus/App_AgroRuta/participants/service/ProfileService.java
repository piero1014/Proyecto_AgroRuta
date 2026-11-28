package site.clikplus.App_AgroRuta.participants.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantProfile;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantType;
import site.clikplus.App_AgroRuta.participants.domain.RegistrationRole;
import site.clikplus.App_AgroRuta.participants.repository.ParticipantProfileRepository;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.ProfileFields;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.ProfileResponse;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.UpdateProfileRequest;

/** Perfil privado del participante (ADR-044): alta en el registro, lectura y edicion por el propio participante. */
@Service
public class ProfileService {

    public static final String EMAIL_TAKEN_CODE = "EMAIL_TAKEN";

    private final ParticipantProfileRepository profiles;
    private final ParticipantService participants;
    private final Clock clock;

    public ProfileService(ParticipantProfileRepository profiles, ParticipantService participants, Clock clock) {
        this.profiles = profiles;
        this.participants = participants;
        this.clock = clock;
    }

    public static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    /** Reglas por rol y por tipo de documento. {@code prefix} antepone la ruta del campo en los errores. */
    public static void validate(RegistrationRole role, ProfileFields f, String prefix, ValidationErrors errors) {
        if (f == null) {
            return;
        }
        if (f.documentType() != null && !f.documentType().accepts(f.documentNumber() == null ? null : f.documentNumber().trim())) {
            errors.add(prefix + "documentNumber", f.documentType() + ": " + f.documentType().description());
        }
        if (f.location() != null && (f.location().latitude() == null) != (f.location().longitude() == null)) {
            errors.add(prefix + "location", "enviar latitude y longitude juntas o ninguna");
        }
        boolean noProducts = f.mainProducts() == null || f.mainProducts().isEmpty();
        switch (role) {
            case PRODUCER -> {
                if (isBlank(f.operationZone())) {
                    errors.add(prefix + "operationZone", "obligatoria para el productor (zona de produccion)");
                }
                if (noProducts) {
                    errors.add(prefix + "mainProducts", "indique al menos un producto principal");
                }
            }
            case CARRIER -> {
                if (isBlank(f.operationZone())) {
                    errors.add(prefix + "operationZone", "obligatoria para el transportista (zona de operacion)");
                }
                if (isBlank(f.vehicleType())) {
                    errors.add(prefix + "vehicleType", "obligatorio para el transportista");
                }
                if (f.vehicleCapacity() == null) {
                    errors.add(prefix + "vehicleCapacity", "obligatoria para el transportista");
                }
                if (f.vehicleCapacityUnit() == null) {
                    errors.add(prefix + "vehicleCapacityUnit", "obligatoria para el transportista");
                }
            }
            case COLLECTOR -> {
                if (isBlank(f.businessType())) {
                    errors.add(prefix + "businessType", "obligatorio para el acopiador");
                }
                if (noProducts) {
                    errors.add(prefix + "mainProducts", "indique al menos un producto que compra");
                }
            }
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public static RegistrationRole roleFor(ParticipantType type) {
        return switch (type) {
            case PRODUCER -> RegistrationRole.PRODUCER;
            case CARRIER -> RegistrationRole.CARRIER;
            case INTERMEDIARY -> RegistrationRole.COLLECTOR;
        };
    }

    public boolean emailTaken(String normalizedEmail) {
        return profiles.existsByEmail(normalizedEmail);
    }

    /** Alta del perfil al registrarse (dentro de la transaccion del registro). Ya validado. */
    @Transactional
    public ParticipantProfile createForRegistration(UUID participantId, RegistrationRole role, String normalizedEmail,
            ProfileFields fields) {
        return profiles.save(new ParticipantProfile(participantId, role, normalizedEmail, fields.toData(),
                Instant.now(clock)));
    }

    @Transactional(readOnly = true)
    public ProfileResponse get(UUID participantId, String username) {
        Participant p = participants.get(participantId);
        return ProfileResponse.of(p, username, profiles.findById(participantId).orElse(null));
    }

    @Transactional
    public ProfileResponse update(UUID participantId, String username, UpdateProfileRequest r) {
        Participant p = participants.get(participantId);
        ParticipantProfile profile = profiles.findById(participantId).orElse(null);
        RegistrationRole role = profile != null ? profile.getRegistrationRole() : roleFor(p.getParticipantType());
        ValidationErrors errors = new ValidationErrors();
        validate(role, r.profile(), "profile.", errors);
        String email = null;
        if (profile == null) {
            email = normalizeEmail(r.email());
            if (email.isEmpty()) {
                errors.add("email", "obligatorio al completar el perfil por primera vez");
            }
        }
        errors.throwIfAny();
        Instant now = Instant.now(clock);
        p.rename(r.displayName().trim(), now);
        if (profile == null) {
            if (profiles.existsByEmail(email)) {
                throw new BusinessConflictException(EMAIL_TAKEN_CODE, "El correo ya esta registrado", List.of());
            }
            profile = profiles.save(new ParticipantProfile(participantId, role, email, r.profile().toData(), now));
        } else {
            profile.apply(r.profile().toData(), now);
        }
        return ProfileResponse.of(p, username, profile);
    }
}
