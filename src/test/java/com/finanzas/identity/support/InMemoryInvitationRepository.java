package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryInvitationRepository implements InvitationRepository {

    private final List<Invitation> saved = new ArrayList<>();

    public List<Invitation> all() {
        return saved;
    }

    @Override
    public Mono<Invitation> save(Invitation invitation) {
        saved.add(invitation);
        return Mono.just(invitation);
    }

    @Override
    public Mono<Invitation> findById(WorkspaceId workspaceId, UUID id) {
        return Mono.justOrEmpty(saved.stream()
                .filter(i -> i.id().equals(id) && i.workspaceId().equals(workspaceId)).findFirst());
    }

    @Override
    public Mono<Invitation> findByTokenHash(String tokenHash) {
        return Mono.justOrEmpty(saved.stream().filter(i -> i.tokenHash().equals(tokenHash)).findFirst());
    }

    @Override
    public Mono<Boolean> existsPendingByEmail(WorkspaceId workspaceId, EmailAddress email, Instant now) {
        return Mono.just(saved.stream().anyMatch(i -> i.workspaceId().equals(workspaceId)
                && i.email().equals(email) && i.isPending(now)));
    }

    @Override
    public Mono<Void> revokeExpired(WorkspaceId workspaceId, EmailAddress email, Instant now) {
        saved.replaceAll(i -> i.workspaceId().equals(workspaceId) && i.email().equals(email) && i.acceptedAt() == null
                && i.revokedAt() == null && !i.isPending(now) ? new Invitation(i.id(), i.workspaceId(), i.email(), i.role(),
                i.tokenHash(), i.expiresAt(), null, now, i.invitedBy(), i.createdAt()) : i);
        return Mono.empty();
    }

    @Override
    public Flux<Invitation> listPending(WorkspaceId workspaceId, Instant now) {
        return Flux.fromIterable(saved.stream().filter(i -> i.workspaceId().equals(workspaceId) && i.isPending(now))
                .sorted(Comparator.comparing(Invitation::createdAt).reversed()).toList());
    }

    @Override
    public Flux<Invitation> findPendingByEmail(EmailAddress email, Instant now) {
        return Flux.fromIterable(saved.stream().filter(i -> i.email().equals(email) && i.isPending(now))
                .sorted(Comparator.comparing(Invitation::createdAt).reversed()).toList());
    }

    @Override
    public Mono<Boolean> markAccepted(UUID id, Instant at) {
        return transition(id, at, true);
    }

    @Override
    public Mono<Boolean> markRevoked(UUID id, Instant at) {
        return transition(id, at, false);
    }

    @Override
    public Mono<Void> revokeAll(WorkspaceId workspaceId, Instant at) {
        return Mono.fromRunnable(() -> saved.replaceAll(i -> i.workspaceId().equals(workspaceId) && i.acceptedAt() == null
                && i.revokedAt() == null ? i.revoked(at) : i));
    }

    private Mono<Boolean> transition(UUID id, Instant at, boolean accept) {
        for (int i = 0; i < saved.size(); i++) {
            Invitation current = saved.get(i);
            if (current.id().equals(id)) {
                if (!current.isPending(at)) {
                    return Mono.just(false);
                }
                saved.set(i, accept ? current.accepted(at) : current.revoked(at));
                return Mono.just(true);
            }
        }
        return Mono.just(false);
    }
}
