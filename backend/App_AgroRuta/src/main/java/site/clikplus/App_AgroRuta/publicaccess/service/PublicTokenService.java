package site.clikplus.App_AgroRuta.publicaccess.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.publicaccess.domain.PublicLotToken;
import site.clikplus.App_AgroRuta.publicaccess.domain.PublicTokenStatus;
import site.clikplus.App_AgroRuta.publicaccess.repository.PublicLotTokenRepository;

/**
 * Emision de tokens publicos opacos y construccion de la URL del QR.
 * Token: 32 bytes de SecureRandom codificados en Base64 URL-safe sin relleno (43 caracteres, 256 bits).
 */
@Service
public class PublicTokenService {

    private static final int TOKEN_BYTES = 32;
    /** Formato aceptado para tokens entrantes; cualquier otro valor se trata como inexistente. */
    private static final Pattern TOKEN_FORMAT = Pattern.compile("^[A-Za-z0-9_-]{20,128}$");

    private final SecureRandom secureRandom = new SecureRandom();
    private final PublicLotTokenRepository repository;
    private final PublicTraceabilityProperties properties;
    private final Clock clock;

    public PublicTokenService(PublicLotTokenRepository repository, PublicTraceabilityProperties properties, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public PublicLotToken issueFor(ProductLot lot) {
        PublicLotToken token = new PublicLotToken(generateToken(), lot, Instant.now(clock));
        return repository.save(token);
    }

    @Transactional(readOnly = true)
    public Optional<String> activePublicUrlFor(UUID lotId) {
        return repository.findFirstByLot_IdAndStatusOrderByCreatedAtDesc(lotId, PublicTokenStatus.ACTIVE)
                .map(t -> publicUrl(t.getToken()));
    }

    public String publicUrl(String token) {
        return properties.baseUrl() + "/" + token;
    }

    public static boolean hasValidFormat(String token) {
        return token != null && TOKEN_FORMAT.matcher(token).matches();
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
