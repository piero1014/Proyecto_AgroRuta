package site.clikplus.App_AgroRuta.common.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Origenes permitidos para clientes web (variable CORS_ALLOWED_ORIGINS, separada por comas). */
@ConfigurationProperties(prefix = "agroruta.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
