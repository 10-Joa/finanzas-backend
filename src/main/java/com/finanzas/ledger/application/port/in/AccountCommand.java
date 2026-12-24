package com.finanzas.ledger.application.port.in;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Datos de una cuenta al crearla o editarla. Todo llega como texto o número para que un valor inválido responda
 * VALIDATION_ERROR indicando el campo. Al crear, openingBalance vacío es 0; al editar, vacío conserva el saldo actual.
 * Los campos de tarjeta solo se aceptan si el tipo es CREDIT_CARD.
 */
public record AccountCommand(String name, String type, UUID customTypeId, String currency, BigDecimal openingBalance,
                             String paymentUrl, Integer closingDay, Integer dueDay, BigDecimal creditLimit) {
}
