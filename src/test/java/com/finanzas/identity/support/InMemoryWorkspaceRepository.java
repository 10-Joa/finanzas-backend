package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.Workspace;
import java.util.ArrayList;
import java.util.List;
import reactor.core.publisher.Mono;

public class InMemoryWorkspaceRepository implements WorkspaceRepository {

    private final List<Workspace> saved = new ArrayList<>();

    public List<Workspace> all() {
        return saved;
    }

    @Override
    public Mono<Workspace> save(Workspace workspace) {
        saved.add(workspace);
        return Mono.just(workspace);
    }
}
