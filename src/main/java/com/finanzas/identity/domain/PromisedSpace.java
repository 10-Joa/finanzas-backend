package com.finanzas.identity.domain;

import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Instant;

/**
 * Un espacio que su dueño, al eliminar su cuenta, decidió pasar a otra persona cuando llegue el día.
 *
 * @param postponed ese día se movió para que el dueño tenga tiempo de elegir a otra
 */
public record PromisedSpace(WorkspaceId workspaceId, String name, UserId owner, Instant at, boolean postponed) {

    /** El mismo, si queda al menos hasta {@code earliest}; si no, con esa fecha. */
    public PromisedSpace notBefore(Instant earliest) {
        return at.isBefore(earliest) ? new PromisedSpace(workspaceId, name, owner, earliest, true) : this;
    }
}
