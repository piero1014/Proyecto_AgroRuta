package site.clikplus.App_AgroRuta.publicaccess.web;

import java.net.URI;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import site.clikplus.App_AgroRuta.publicaccess.service.PublicTokenService;
import site.clikplus.App_AgroRuta.publicaccess.service.PublicTraceabilityService;
import site.clikplus.App_AgroRuta.publicaccess.web.dto.PublicTraceabilityResponse;

/** Endpoints publicos (sin autenticacion) de consulta de trazabilidad por QR. */
@RestController
public class PublicTraceabilityController {

    private final PublicTraceabilityService service;
    private final String webPageUrl;

    public PublicTraceabilityController(PublicTraceabilityService service,
            @Value("${agroruta.public-traceability.web-page-url:}") String webPageUrl) {
        this.service = service;
        this.webPageUrl = webPageUrl == null || webPageUrl.isBlank() ? null
                : webPageUrl.endsWith("/") ? webPageUrl.substring(0, webPageUrl.length() - 1) : webPageUrl;
    }

    /** Ficha publica JSON (sin autenticacion). La consume la pagina web /traceability/{token} y la app final. */
    @GetMapping("/api/v1/public/traceability/{token}")
    public ResponseEntity<PublicTraceabilityResponse> getByToken(@PathVariable String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(30)).cachePublic())
                .body(service.findByToken(token));
    }

    /**
     * URL antigua del QR ({@code <PUBLIC_TRACEABILITY_BASE_URL>/<token>} con base http://host:8080/lote). Si se
     * configuro {@code PUBLIC_TRACEABILITY_WEB_URL} (p. ej. https://agroruta.pe/traceability), redirige a la pagina
     * web publica; si no, a la consulta JSON. Asi los QR ya impresos siguen funcionando (ADR-050).
     */
    @GetMapping("/lote/{token}")
    public ResponseEntity<Void> openFromQr(@PathVariable String token) {
        if (!PublicTokenService.hasValidFormat(token)) {
            return ResponseEntity.notFound().build();
        }
        String target = webPageUrl != null ? webPageUrl + "/" + token : "/api/v1/public/traceability/" + token;
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
    }
}
