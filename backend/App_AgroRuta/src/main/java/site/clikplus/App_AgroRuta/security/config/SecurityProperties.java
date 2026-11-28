package site.clikplus.App_AgroRuta.security.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracion de seguridad (ADR-042). Secretos y credenciales SOLO por variables de entorno:
 * JWT_SECRET, BOOTSTRAP_ADMIN_USERNAME, BOOTSTRAP_ADMIN_PASSWORD.
 *
 * @param enabled       si es false (solo pruebas de los Sprints 1-4) no se exige autenticacion
 * @param jwtSecret     clave HS256 de al menos 32 bytes
 * @param tokenTtl      vigencia del token de acceso
 */
@ConfigurationProperties(prefix = "agroruta.security")
public record SecurityProperties(Boolean enabled, String jwtSecret, Duration tokenTtl, String bootstrapAdminUsername,
        String bootstrapAdminPassword) {

    public SecurityProperties {
        enabled = enabled == null || enabled;
        tokenTtl = tokenTtl == null ? Duration.ofHours(8) : tokenTtl;
    }

    public boolean isEnabled() {
        return enabled;
    }
}
