package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryMembershipRepository implements MembershipRepository {

    private final List<Membership> saved = new ArrayList<>();
    private final InMemoryUserRepository users;

    public InMemoryMembershipRepository() {
        this(new InMemoryUserRepository());
    }

    /** Con el repositorio de usuarios para poder armar los miembros con nombre y correo. */
    public InMemoryMembershipRepository(InMemoryUserRepository users) {
        this.users = users;
    }

    public List<Membership> all() {
        return saved;
    }

    @Override
    public Mono<Membership> save(Membership membership) {
        saved.add(membership);
        return Mono.just(membership);
    }

    @Override
    public Mono<Membership> find(UserId userId, WorkspaceId workspaceId) {
        return Mono.justOrEmpty(saved.stream()
                .filter(m -> m.userId().equals(userId) && m.workspaceId().equals(workspaceId)).findFirst());
    }

    @Override
    public Flux<Member> listMembers(WorkspaceId workspaceId) {
        return Flux.fromIterable(saved.stream()
                .filter(m -> m.workspaceId().equals(workspaceId))
                .map(this::toMember).flatMap(Optional::stream)
                .sorted(Comparator.comparing((Member m) -> !m.isOwner()).thenComparing(m -> m.name().toLowerCase()))
                .toList());
    }

    @Override
    public Mono<Member> findMember(WorkspaceId workspaceId, UserId userId) {
        return find(userId, workspaceId).flatMap(m -> Mono.justOrEmpty(toMember(m)));
    }

    @Override
    public Mono<Void> lock(WorkspaceId workspaceId) {
        return Mono.empty();
    }

    @Override
    public Mono<Boolean> updateRole(WorkspaceId workspaceId, UserId userId, Role role) {
        return remove(workspaceId, userId).doOnNext(found -> {
            if (found) {
                saved.add(new Membership(userId, workspaceId, role));
            }
        });
    }

    @Override
    public Mono<Boolean> remove(WorkspaceId workspaceId, UserId userId) {
        return Mono.fromSupplier(() -> saved.removeIf(m -> m.userId().equals(userId) && m.workspaceId().equals(workspaceId) && m.role() != Role.OWNER));
    }

    @Override
    public Mono<Boolean> removeOwner(WorkspaceId workspaceId, UserId userId) {
        return Mono.fromSupplier(() -> saved.removeIf(m -> m.userId().equals(userId) && m.workspaceId().equals(workspaceId) && m.role() == Role.OWNER));
    }

    @Override
    public Mono<Boolean> isMemberByEmail(WorkspaceId workspaceId, EmailAddress email) {
        return Mono.just(saved.stream().filter(m -> m.workspaceId().equals(workspaceId))
                .anyMatch(m -> toMember(m).map(member -> member.email().equals(email)).orElse(false)));
    }

    private Optional<Member> toMember(Membership membership) {
        return users.all().stream().filter(u -> u.id().equals(membership.userId())).findFirst()
                .map((User u) -> new Member(u.id(), u.name(), u.email(), membership.role(), u.deletionAt() != null));
    }
}
