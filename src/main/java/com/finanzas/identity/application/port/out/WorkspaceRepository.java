package com.finanzas.identity.application.port.out;

import com.finanzas.identity.domain.Workspace;
import reactor.core.publisher.Mono;

public interface WorkspaceRepository {

    Mono<Workspace> save(Workspace workspace);
}
