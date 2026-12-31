package com.finanzas.recurring.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.recurring.domain.RecurringRule;
import java.util.UUID;
import reactor.core.publisher.Mono;

/** Crear, editar y borrar reglas recurrentes. Rol mínimo: EDITOR. Al editar, los movimientos por confirmar toman los
 * datos nuevos; los confirmados no se tocan. Borrar no toca ninguno. */
public interface ManageRecurringRulesUseCase {

    Mono<RecurringRule> create(WorkspaceAccess access, RecurringRuleCommand command);

    Mono<RecurringRule> update(WorkspaceAccess access, UUID ruleId, RecurringRuleCommand command);

    Mono<Void> delete(WorkspaceAccess access, UUID ruleId);
}
