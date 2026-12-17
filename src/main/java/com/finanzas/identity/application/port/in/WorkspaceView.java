package com.finanzas.identity.application.port.in;

import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.Workspace;

/** Un espacio con el rol que tiene en él la persona que lo consulta. */
public record WorkspaceView(Workspace workspace, Role role) {
}
