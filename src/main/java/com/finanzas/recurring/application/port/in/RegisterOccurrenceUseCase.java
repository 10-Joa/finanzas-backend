package com.finanzas.recurring.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.recurring.domain.RecurringRule;
import java.util.UUID;
import reactor.core.publisher.Mono;

/**
 * Registrar la próxima vez de una regla sin esperar a su día, con la fecha y el monto reales (un sueldo que se adelanta por
 * un feriado). La regla pasa al mes siguiente: ese mes ya no se genera. Rol mínimo: EDITOR.
 */
public interface RegisterOccurrenceUseCase {

    Mono<RecurringRule> register(WorkspaceAccess access, UUID ruleId, RegisterOccurrenceCommand command);
}
