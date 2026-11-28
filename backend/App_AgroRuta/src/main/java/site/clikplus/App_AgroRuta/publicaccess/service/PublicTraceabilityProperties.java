package site.clikplus.App_AgroRuta.publicaccess.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param baseUrl URL base publica que se codifica en el QR (PUBLIC_TRACEABILITY_BASE_URL).
 *                La URL final es {@code <baseUrl>/<publicToken>}. No codificar dominios de produccion.
 */
@ConfigurationProperties(prefix = "agroruta.public-traceability")
public record PublicTraceabilityProperties(String baseUrl) {

    public PublicTraceabilityProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("agroruta.public-traceability.base-url (PUBLIC_TRACEABILITY_BASE_URL) es obligatorio");
        }
        baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
