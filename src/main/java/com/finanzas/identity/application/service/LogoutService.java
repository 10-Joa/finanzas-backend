package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.in.LogoutUseCase;
import com.finanzas.identity.application.port.out.OpaqueTokens;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.shared.domain.UserId;
import java.time.Clock;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class LogoutService implements LogoutUseCase {

    private final RefreshTokenRepository refreshTokens;
    private final OpaqueTokens opaqueTokens;
    private final Clock clock;

    LogoutService(RefreshTokenRepository refreshTokens, OpaqueTokens opaqueTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.opaqueTokens = opaqueTokens;
        this.clock = clock;
    }

    /** Idempotente: si el token no existe, ya está anulado o es de otra persona, no hace nada y termina bien. */
    @Override
    public Mono<Void> logout(UserId userId, String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return Mono.empty();
        }
        return refreshTokens.findByHash(opaqueTokens.hash(refreshToken))
                .filter(token -> token.userId().equals(userId) && !token.isRevoked())
                .flatMap(token -> refreshTokens.revoke(token.id(), null, clock.instant()))
                .then();
    }
}
