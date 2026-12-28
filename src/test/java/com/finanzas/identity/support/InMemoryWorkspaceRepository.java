package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public class InMemoryWorkspaceRepository implements WorkspaceRepository {

    private final List<Workspace> saved = new ArrayList<>();
    private final InMemoryMembershipRepository memberships;

    public InMemoryWorkspaceRepository() {
        this(new InMemoryMembershipRepository());
    }

    /** Con el repositorio de membresías para poder listar los espacios de una persona. */
    public InMemoryWorkspaceRepository(InMemoryMembershipRepository memberships) {
        this.memberships = memberships;
    }

    public List<Workspace> all() {
        return saved;
    }

    @Override
    public Mono<Workspace> save(Workspace workspace) {
        saved.add(workspace);
        return Mono.just(workspace);
    }

    @Override
    public Mono<Workspace> findById(WorkspaceId id) {
        return Mono.justOrEmpty(saved.stream().filter(w -> w.id().equals(id)).findFirst());
    }

    @Override
    public Mono<Workspace> update(Workspace workspace) {
        saved.replaceAll(w -> w.id().equals(workspace.id()) ? workspace : w);
        return Mono.just(workspace);
    }

    @Override
    public Mono<Long> countOwnedForUpdate(UserId userId) {
        return findByMember(userId).filter(space -> space.role() == Role.OWNER).count();
    }

    @Override
    public Flux<UserWorkspace> findByMember(UserId userId) {
        return Flux.fromIterable(memberships.all().stream().filter(m -> m.userId().equals(userId))
                .flatMap(m -> saved.stream().filter(w -> w.id().equals(m.workspaceId()))
                        .map(w -> new UserWorkspace(w, m.role())))
                .toList());
    }
}
