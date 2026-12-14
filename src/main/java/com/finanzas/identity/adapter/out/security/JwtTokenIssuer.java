package com.finanzas.identity.adapter.out.security;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.TokenIssuer;
import com.finanzas.identity.domain.User;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Emite el JWT de acceso firmado con RS256: sub = id del usuario, sid = id de la sesión, más correo, emisor,
 * emisión, vencimiento e id único. El encabezado lleva el kid de la clave que firmó.
 */
@Component
class JwtTokenIssuer implements TokenIssuer {

    private final JwtEncoder encoder;
    private final JwtKeyProvider keys;
    private final IdentityProperties properties;
    private final Clock clock;

    JwtTokenIssuer(JwtEncoder encoder, JwtKeyProvider keys, IdentityProperties properties, Clock clock) {
        this.encoder = encoder;
        this.keys = keys;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public AccessToken issue(User user, UUID sessionId) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.jwtIssuer())
                .subject(user.id().value().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString())
                .claim("email", user.email().value())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.keyId()).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, properties.accessTokenTtl().toSeconds());
    }
}
