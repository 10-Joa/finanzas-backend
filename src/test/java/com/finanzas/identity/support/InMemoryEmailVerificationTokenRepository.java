package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.EmailVerificationTokenRepository;
import com.finanzas.identity.domain.EmailVerificationToken;
import com.finanzas.shared.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Mono;

public class InMemoryEmailVerificationTokenRepository implements EmailVerificationTokenRepository {

    private final List<EmailVerificationToken> open = new ArrayList<>();

    @Override
    public Mono<EmailVerificationToken> save(EmailVerificationToken token) {
        open.add(token);
        return Mono.just(token);
    }

    @Override
    public Mono<Boolean> consume(UserId userId, String tokenHash, Instant at) {
        return Mono.fromSupplier(() -> open.removeIf(t -> t.tokenHash().equals(tokenHash) && t.userId().equals(userId) && at.isBefore(t.expiresAt())));
    }

    @Override
    public Mono<Long> deleteExpired(Instant before) {
        return Mono.fromSupplier(() -> {
            int total = open.size();
            open.removeIf(t -> t.expiresAt().isBefore(before));
            return (long) (total - open.size());
        });
    }
}
