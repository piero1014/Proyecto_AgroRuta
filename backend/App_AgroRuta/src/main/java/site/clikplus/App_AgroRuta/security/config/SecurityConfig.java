package site.clikplus.App_AgroRuta.security.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.repository.UserAccountRepository;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;
import site.clikplus.App_AgroRuta.security.service.TokenService;

/**
 * Matriz de permisos del servidor (ADR-042):
 * <ul>
 * <li>Publico: login, consulta publica del QR y redireccion /lote.</li>
 * <li>REGULATOR (fiscalizador): reportes agregados y supervision/trazabilidad de solo lectura (/oversight, sin
 * precios ni documentos, ADR-048).</li>
 * <li>ADMIN ademas: gestion de datos antiguos y auditoria (/admin, ADR-049).</li>
 * <li>ADMIN: lectura global, participantes, usuarios y reportes; no opera en el marketplace ni en la logistica.</li>
 * <li>OPERATOR: lectura y operaciones; la identidad declarada debe ser la suya (IdentityBindingAdvice y
 * PrivateResourceAccessInterceptor).</li>
 * </ul>
 */
@Configuration
public class SecurityConfig {

    private static final int MIN_SECRET_BYTES = 32;

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecretKey jwtKey(SecurityProperties properties) {
        String secret = properties.jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            if (properties.isEnabled()) {
                throw new IllegalStateException("Defina JWT_SECRET (agroruta.security.jwt-secret) con al menos "
                        + MIN_SECRET_BYTES + " bytes. No se incluye una clave por defecto en el codigo.");
            }
            // Seguridad desactivada (solo pruebas): clave aleatoria efimera, nunca usada para proteger datos.
            secret = UUID.randomUUID() + "-" + UUID.randomUUID();
        }
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(TokenService.ISSUER));
        return decoder;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityProperties properties,
            UserAccountRepository users, Clock clock) throws Exception {
        http.csrf(csrf -> csrf.disable()) // API sin cookies de sesion: el token viaja en Authorization
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable());

        if (!properties.isEnabled()) {
            http.authorizeHttpRequests(a -> a.anyRequest().permitAll());
            return http.build();
        }

        http.authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/register").permitAll()
                .requestMatchers(HttpMethod.PUT, "/api/v1/profile").hasRole("OPERATOR")
                .requestMatchers(HttpMethod.GET, "/api/v1/public/**", "/lote/**").permitAll()
                .requestMatchers("/error").permitAll()
                // Handshake WebSocket: la autenticacion se hace en el CONNECT de STOMP (WebSocketConfig, ADR-046)
                .requestMatchers(HttpMethod.GET, "/ws", "/ws/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/reports/**").hasAnyRole("ADMIN", "REGULATOR")
                // Supervision y trazabilidad de solo lectura (ADR-048); gestion de datos y auditoria (ADR-049)
                .requestMatchers(HttpMethod.GET, "/api/v1/oversight/**").hasAnyRole("ADMIN", "REGULATOR")
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/users/**").hasRole("ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/participants").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/**").hasAnyRole("ADMIN", "OPERATOR")
                .requestMatchers(HttpMethod.POST, "/api/v1/**").hasRole("OPERATOR")
                .anyRequest().denyAll());

        http.oauth2ResourceServer(o -> o
                .jwt(j -> j.jwtAuthenticationConverter(new ActiveUserJwtConverter(users)))
                .authenticationEntryPoint((req, res, ex) -> writeError(res, req, clock, 401, "UNAUTHENTICATED",
                        "Se requiere un token de acceso valido (Authorization: Bearer)")));
        http.exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> writeError(res, req, clock, 401, "UNAUTHENTICATED",
                        "Se requiere un token de acceso valido (Authorization: Bearer)"))
                .accessDeniedHandler((req, res, ex) -> writeError(res, req, clock, 403, "FORBIDDEN_ROLE",
                        "Su rol no permite esta operacion")));
        return http.build();
    }

    /**
     * Convierte el JWT en autoridades ROLE_x y verifica en cada peticion que la cuenta siga activa (una cuenta
     * deshabilitada deja de operar aunque su token no haya vencido).
     */
    static final class ActiveUserJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

        private final UserAccountRepository users;

        ActiveUserJwtConverter(UserAccountRepository users) {
            this.users = users;
        }

        @Override
        public AbstractAuthenticationToken convert(Jwt jwt) {
            UUID userId;
            try {
                userId = UUID.fromString(jwt.getSubject());
            } catch (RuntimeException e) {
                throw new InvalidBearerTokenException("Token sin usuario valido");
            }
            UserAccount user = users.findById(userId).filter(UserAccount::isActive)
                    .orElseThrow(() -> new InvalidBearerTokenException("Cuenta inexistente o deshabilitada"));
            String role = jwt.getClaimAsString(CurrentActor.CLAIM_ROLE);
            if (role == null || !role.equals(user.getRole().name())) {
                throw new InvalidBearerTokenException("El rol del token no coincide con la cuenta");
            }
            return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)), user.getUsername());
        }
    }

    /** Respuesta de error con la estructura comun del contrato (ApiError). */
    static void writeError(HttpServletResponse res, HttpServletRequest req, Clock clock, int status, String code,
            String message) throws IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write("{\"timestamp\":\"" + Instant.now(clock) + "\",\"status\":" + status + ",\"code\":\""
                + code + "\",\"message\":\"" + message + "\",\"details\":[],\"path\":\"" + escape(req.getRequestURI())
                + "\"}");
    }

    private static String escape(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
