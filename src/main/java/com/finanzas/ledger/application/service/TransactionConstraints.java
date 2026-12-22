package com.finanzas.ledger.application.service;

import com.finanzas.shared.domain.ValidationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;

/**
 * Traduce las violaciones de integridad de la base de datos que SÍ son un dato inválido de la persona. Las cuentas y la
 * categoría se validan antes de guardar; lo único que solo comprueba la base es que el proyecto y el trabajo existan
 * (sus tablas pertenecen a un módulo posterior). Cualquier otra violación se deja pasar tal cual.
 */
final class TransactionConstraints {

    private TransactionConstraints() {
    }

    static Throwable translate(DataIntegrityViolationException error) {
        if (error instanceof DuplicateKeyException) {
            return error;
        }
        String text = String.valueOf(error.getMessage());
        // El del trabajo va primero: su nombre empieza igual que el del proyecto.
        if (text.contains("fk_tx_project_item")) {
            return new ValidationException("projectItemId", "El trabajo del proyecto no existe en este espacio");
        }
        if (text.contains("fk_tx_project")) {
            return new ValidationException("projectId", "El proyecto no existe en este espacio");
        }
        return error;
    }
}
