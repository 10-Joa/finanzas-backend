package com.finanzas.identity.adapter.out.security;

import com.finanzas.identity.api.LeavingAccount;
import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.ValidateSessionQuery;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

/**
 * Firma y validación del JWT con RS256 (RSA 2048). La clave privada firma; la pública verifica.
 * Además de la firma, el emisor y el vencimiento, cada token debe pertenecer a una sesión vigente:
 * si la sesión se anuló (renovación, cierre de sesión, cambio de contraseña) el token deja de servir.
 */
@Configuration
class JwtConfig {

    @Bean
    JwtKeyProvider jwtKeyProvider(IdentityProperties props) {
        return JwtKeyProvider.load(Path.of(props.jwtPrivateKeyLocation()), Path.of(props.jwtPublicKeyLocation()),
                props.jwtGenerateKeysIfMissing());
    }

    @Bean
    JwtEncoder jwtEncoder(JwtKeyProvider keys) {
        RSAKey rsaKey = new RSAKey.Builder(keys.publicKey()).privateKey(keys.privateKey()).keyID(keys.keyId()).build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(rsaKey)));
    }

    @Bean
    ReactiveJwtDecoder reactiveJwtDecoder(JwtKeyProvider keys, IdentityProperties props, ValidateSessionQuery sessions) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withPublicKey(keys.publicKey())
                .signatureAlgorithm(SignatureAlgorithm.RS256)
                .build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.jwtIssuer()));
        return token -> decoder.decode(token).flatMap(jwt -> {
            UUID sessionId = sessionIdOf(jwt.getClaimAsString("sid"));
            if (sessionId == null) {
                return Mono.error(new BadJwtException("El token no pertenece a una sesión"));
            }
            return sessions.status(sessionId).flatMap(status -> switch (status) {
                case CLOSED -> Mono.error(new BadJwtException("La sesión fue cerrada o renovada"));
                case OPEN -> Mono.just(jwt);
                // No viene firmado: se mira en cada petición, así que al recuperar la cuenta el mismo token vuelve a servir para todo
                case LEAVING -> Mono.just(Jwt.withTokenValue(jwt.getTokenValue()).headers(h -> h.putAll(jwt.getHeaders()))
                        .claims(c -> c.putAll(jwt.getClaims())).claim(LeavingAccount.CLAIM, true).build());
            });
        });
    }

    private static UUID sessionIdOf(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
