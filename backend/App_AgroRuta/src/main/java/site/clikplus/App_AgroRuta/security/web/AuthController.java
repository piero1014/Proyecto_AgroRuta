package site.clikplus.App_AgroRuta.security.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import site.clikplus.App_AgroRuta.security.service.AuthService;
import site.clikplus.App_AgroRuta.security.service.AuthenticationFailedException;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;
import site.clikplus.App_AgroRuta.security.service.RegistrationService;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.RegisterRequest;
import site.clikplus.App_AgroRuta.security.service.UserAccountService;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.LoginRequest;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.LoginResponse;
import site.clikplus.App_AgroRuta.security.web.dto.AuthDtos.UserResponse;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService auth;
    private final UserAccountService users;
    private final CurrentActor currentActor;
    private final RegistrationService registration;

    public AuthController(AuthService auth, UserAccountService users, CurrentActor currentActor,
            RegistrationService registration) {
        this.auth = auth;
        this.users = users;
        this.currentActor = currentActor;
        this.registration = registration;
    }

    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        AuthService.LoginResult r = auth.login(request.username(), request.password());
        return new LoginResponse(r.token().value(), "Bearer", r.token().expiresAt(),
                UserResponse.of(r.user(), users.participantName(r.user().getParticipantId())));
    }

    /** Auto-registro publico desde la app operativa (ADR-044). 201 con el mismo cuerpo que el login. */
    @PostMapping("/register")
    public ResponseEntity<LoginResponse> register(@Valid @RequestBody RegisterRequest request) {
        AuthService.LoginResult r = registration.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(new LoginResponse(r.token().value(), "Bearer",
                r.token().expiresAt(), UserResponse.of(r.user(), request.displayName().trim())));
    }

    @GetMapping("/me")
    public UserResponse me() {
        var user = auth.me(currentActor.get().orElseThrow(AuthenticationFailedException::new));
        return UserResponse.of(user, users.participantName(user.getParticipantId()));
    }
}
