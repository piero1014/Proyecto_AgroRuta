package site.clikplus.App_AgroRuta.security.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;

@Service
public class AuthService {

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Clock clock;

    /** Hash de referencia para igualar el tiempo de respuesta cuando el usuario no existe. */
    private final String dummyHash;

    public AuthService(UserAccountRepository users, PasswordEncoder encoder, TokenService tokens, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = encoder.encode("dummy-password-for-timing");
    }

    public record LoginResult(UserAccount user, TokenService.IssuedToken token) {
    }

    /** Usuario inexistente, contrasena incorrecta o cuenta deshabilitada: misma respuesta 401. */
    @Transactional
    public LoginResult login(String username, String password) {
        UserAccount user = users.findByUsername(UserAccountService.normalize(username)).orElse(null);
        if (user == null) {
            encoder.matches(password, dummyHash);
            throw new AuthenticationFailedException();
        }
        if (!encoder.matches(password, user.getPasswordHash()) || !user.isActive()) {
            throw new AuthenticationFailedException();
        }
        user.recordLogin(Instant.now(clock));
        return new LoginResult(user, tokens.issue(user));
    }

    @Transactional(readOnly = true)
    public UserAccount me(Actor actor) {
        return users.findById(actor.userId()).orElseThrow(AuthenticationFailedException::new);
    }
}
