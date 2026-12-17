package com.finanzas.identity.application.port.in;

import com.finanzas.shared.domain.UserId;
import java.util.List;
import reactor.core.publisher.Mono;

/** Crea un espacio nuevo; quien lo crea queda como dueño. */
public interface CreateWorkspaceUseCase {

    Mono<WorkspaceView> create(UserId userId, CreateWorkspaceCommand command);

    /**
     * name, baseCurrency y timezone son obligatorios. weekStartsOn, cardAccountingMode y enabledModules son
     * opcionales: sin ellos se usan LUNES, ON_PAYMENT y todos los módulos. Todo llega como texto para que un valor
     * inválido responda VALIDATION_ERROR indicando el campo.
     */
    record CreateWorkspaceCommand(String name, String baseCurrency, String timezone, String weekStartsOn,
                                  String cardAccountingMode, List<String> enabledModules) {
    }
}
