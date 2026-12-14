package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.UserView;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.TokenIssuer;
import com.finanzas.identity.domain.RefreshToken;
import com.finanzas.identity.domain.User;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/** Abre una sesión: emite el access token y crea (guardando solo su hash) el refresh token. */
@Component
class SessionIssuer {

    private final TokenIssuer tokenIssuer;
    private final OpaqueTokens opaqueTokens;
    private final RefreshTokenRepository refreshTokens;
    private final IdentityProperties properties;
    private final Clock clock;

    SessionIssuer(TokenIssuer tokenIssuer, OpaqueTokens opaqueTokens, RefreshTokenRepository refreshTokens,
                  IdentityProperties properties, Clock clock) {
        this.tokenIssuer = tokenIssuer;
        this.opaqueTokens = opaqueTokens;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.clock = clock;
    }

    Mono<AuthSession> open(User user) {
        return open(user, UUID.randomUUID());
    }

    Mono<AuthSession> open(User user, UUID refreshTokenId) {
        Instant now = clock.instant();
        String plainRefresh = opaqueTokens.generate();
        RefreshToken refresh = new RefreshToken(refreshTokenId, user.id(), opaqueTokens.hash(plainRefresh),
                now.plus(properties.refreshTokenTtl()), null, null);
        TokenIssuer.AccessToken access = tokenIssuer.issue(user, refreshTokenId);
        return refreshTokens.save(refresh)
                .thenReturn(new AuthSession(UserView.from(user), access.value(), plainRefresh, access.expiresInSeconds()));
    }
}
