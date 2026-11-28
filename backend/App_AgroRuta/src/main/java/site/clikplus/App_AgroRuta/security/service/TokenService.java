package site.clikplus.App_AgroRuta.security.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import site.clikplus.App_AgroRuta.security.config.SecurityProperties;
import site.clikplus.App_AgroRuta.security.domain.UserAccount;

/** Emite tokens de acceso JWT HS256 (sin estado en el servidor). */
@Service
public class TokenService {

    public static final String ISSUER = "agroruta";

    private final JwtEncoder encoder;
    private final SecurityProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, SecurityProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public record IssuedToken(String value, Instant expiresAt) {
    }

    public IssuedToken issue(UserAccount user) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(properties.tokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim(CurrentActor.CLAIM_USERNAME, user.getUsername())
                .claim(CurrentActor.CLAIM_ROLE, user.getRole().name());
        if (user.getParticipantId() != null) {
            claims.claim(CurrentActor.CLAIM_PARTICIPANT, user.getParticipantId().toString());
        }
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
                .getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
