package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Flux;

/** Los espacios a los que pertenece la persona, con su rol en cada uno. */
public interface ListWorkspacesQuery {

    Flux<WorkspaceView> list(UserId userId);
}
