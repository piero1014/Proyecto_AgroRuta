package site.clikplus.App_AgroRuta.security.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.participants.service.ProfileService;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.CreateParticipantRequest;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.domain.UserRole;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.RegisterRequest;

/**
 * Auto-registro desde la app (ADR-044): participante + perfil privado + cuenta OPERATOR en una sola transaccion.
 * La cuenta queda ACTIVA; el administrador puede deshabilitarla desde la web.
 */
@Service
public class RegistrationService {

    private final ParticipantService participants;
    private final ProfileService profiles;
    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Clock clock;

    public RegistrationService(ParticipantService participants, ProfileService profiles, UserAccountRepository users,
            PasswordEncoder encoder, TokenService tokens, Clock clock) {
        this.participants = participants;
        this.profiles = profiles;
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.clock = clock;
    }

    @Transactional
    public AuthService.LoginResult register(RegisterRequest r) {
        ValidationErrors errors = new ValidationErrors();
        ProfileService.validate(r.role(), r.profile(), "profile.", errors);
        errors.throwIfAny();

        String email = ProfileService.normalizeEmail(r.email());
        if (users.existsByUsername(email) || profiles.emailTaken(email)) {
            throw new BusinessConflictException(ProfileService.EMAIL_TAKEN_CODE, "El correo ya esta registrado",
                    List.of());
        }
        Participant participant = participants.create(new CreateParticipantRequest(r.displayName().trim(),
                r.role().participantType(), Set.of()));
        profiles.createForRegistration(participant.getId(), r.role(), email, r.profile());
        Instant now = Instant.now(clock);
        UserAccount user = users.save(new UserAccount(email, encoder.encode(r.password()), UserRole.OPERATOR,
                participant.getId(), now));
        user.recordLogin(now);
        return new AuthService.LoginResult(user, tokens.issue(user));
    }
}
