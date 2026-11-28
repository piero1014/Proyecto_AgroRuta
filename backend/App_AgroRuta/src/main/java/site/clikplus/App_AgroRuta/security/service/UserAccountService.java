package site.clikplus.App_AgroRuta.security.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.security.config.SecurityProperties;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.domain.UserRole;
import site.clikplus.App_AgroRuta.security.domain.UserStatus;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.CreateUserRequest;

/** Gestion de cuentas (solo ADMIN) y creacion del primer administrador desde variables de entorno. */
@Service
public class UserAccountService implements ApplicationRunner {

    public static final String NOT_FOUND_CODE = "USER_NOT_FOUND";
    public static final String USERNAME_TAKEN_CODE = "USERNAME_TAKEN";

    private static final Logger log = LoggerFactory.getLogger(UserAccountService.class);

    private final UserAccountRepository repository;
    private final ParticipantService participants;
    private final PasswordEncoder encoder;
    private final SecurityProperties properties;
    private final CurrentActor currentActor;
    private final Clock clock;

    public UserAccountService(UserAccountRepository repository, ParticipantService participants, PasswordEncoder encoder,
            SecurityProperties properties, CurrentActor currentActor, Clock clock) {
        this.repository = repository;
        this.participants = participants;
        this.encoder = encoder;
        this.properties = properties;
        this.currentActor = currentActor;
        this.clock = clock;
    }

    static String normalize(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public UserAccount create(CreateUserRequest r) {
        ValidationErrors errors = new ValidationErrors();
        if (r.role() == UserRole.OPERATOR && r.participantId() == null) {
            errors.add("participantId", "obligatorio para el rol OPERATOR");
        }
        if (r.role() != UserRole.OPERATOR && r.participantId() != null) {
            errors.add("participantId", "solo el rol OPERATOR representa a un participante");
        }
        errors.throwIfAny();
        if (r.participantId() != null) {
            participants.get(r.participantId()); // 404 PARTICIPANT_NOT_FOUND si no existe
        }
        String username = normalize(r.username());
        if (repository.existsByUsername(username)) {
            throw new BusinessConflictException(USERNAME_TAKEN_CODE, "El nombre de usuario ya existe", List.of());
        }
        return repository.save(new UserAccount(username, encoder.encode(r.password()), r.role(), r.participantId(),
                Instant.now(clock)));
    }

    @Transactional(readOnly = true)
    public UserAccount get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Usuario no encontrado"));
    }

    @Transactional(readOnly = true)
    public Page<UserAccount> list(int page, int size) {
        return repository.findAll(Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @Transactional
    public UserAccount changeStatus(UUID id, UserStatus status) {
        UserAccount user = get(id);
        if (status == UserStatus.DISABLED && currentActor.get().map(a -> a.userId().equals(id)).orElse(false)) {
            throw new ForbiddenOperationException("CANNOT_DISABLE_SELF",
                    "Un administrador no puede deshabilitar su propia cuenta");
        }
        user.changeStatus(status, Instant.now(clock));
        return user;
    }

    @Transactional(readOnly = true)
    public String participantName(UUID participantId) {
        return participantId == null ? null : participants.get(participantId).getDisplayName();
    }

    /** Crea el primer administrador si no existe ninguno y las variables BOOTSTRAP_ADMIN_* estan definidas. */
    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.isEnabled() || repository.existsByRole(UserRole.ADMIN)) {
            return;
        }
        String username = normalize(properties.bootstrapAdminUsername());
        String password = properties.bootstrapAdminPassword();
        if (username.isEmpty() || password == null || password.length() < 8) {
            log.warn("No hay administradores. Defina BOOTSTRAP_ADMIN_USERNAME y BOOTSTRAP_ADMIN_PASSWORD "
                    + "(>= 8 caracteres) para crear el primero al arrancar.");
            return;
        }
        repository.save(new UserAccount(username, encoder.encode(password), UserRole.ADMIN, null, Instant.now(clock)));
        log.info("Administrador inicial {} creado desde BOOTSTRAP_ADMIN_USERNAME.", username);
    }
}
