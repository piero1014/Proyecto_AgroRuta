package site.clikplus.App_AgroRuta.security.web.dto;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.participants.domain.RegistrationRole;
import site.clikplus.App_AgroRuta.participants.web.dto.ProfileDtos.ProfileFields;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.domain.UserRole;
import site.clikplus.App_AgroRuta.security.domain.UserStatus;

/** DTO de autenticacion y cuentas (contracts/domain-contracts.md §11). */
public final class AuthDtos {

    private AuthDtos() {
    }

    /** {@code username} acepta el usuario o, en cuentas auto-registradas, el correo (que es el usuario). */
    public record LoginRequest(@NotBlank @Size(max = 120) String username, @NotBlank @Size(max = 200) String password) {
    }

    /**
     * Cuerpo de POST /api/v1/auth/register (publico, ADR-044). Crea participante + perfil privado + cuenta OPERATOR
     * con usuario = correo, y devuelve el mismo {@link LoginResponse} que el login.
     */
    public record RegisterRequest(
            @NotNull RegistrationRole role,
            @NotBlank @Size(max = 150) String displayName,
            @NotBlank @Email @Size(max = 120) String email,
            @NotBlank @Size(min = 8, max = 200, message = "entre 8 y 200 caracteres") String password,
            @NotNull @Valid ProfileFields profile) {
    }

    public record LoginResponse(String accessToken, String tokenType, Instant expiresAt, UserResponse user) {
    }

    /** No incluye el hash de la contrasena. participantDisplayName solo para OPERATOR. */
    public record UserResponse(UUID id, String username, UserRole role, UUID participantId,
            String participantDisplayName, UserStatus status, Instant createdAt, Instant lastLoginAt) {

        public static UserResponse of(UserAccount u, String participantDisplayName) {
            return new UserResponse(u.getId(), u.getUsername(), u.getRole(), u.getParticipantId(),
                    participantDisplayName, u.getStatus(), u.getCreatedAt(), u.getLastLoginAt());
        }
    }

    public record CreateUserRequest(
            @NotBlank @Pattern(regexp = "^[a-zA-Z0-9._-]{3,60}$", message = "3 a 60 caracteres: letras, numeros, punto, guion o guion bajo") String username,
            @NotBlank @Size(min = 8, max = 200, message = "entre 8 y 200 caracteres") String password,
            @NotNull UserRole role,
            UUID participantId) {
    }

    public record ChangeStatusRequest(@NotNull UserStatus status) {
    }
}
