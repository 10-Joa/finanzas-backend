package com.finanzas.ledger.application.service;

import com.finanzas.ledger.application.port.in.TransactionCommand;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * Huella (SHA-256) del cuerpo de un registro, para distinguir un REINTENTO (misma clave, mismo cuerpo) de un uso
 * indebido de la clave (misma clave, otro cuerpo). Normaliza lo que no cambia el significado: mayúsculas del tipo,
 * ceros finales de los montos, espacios de la nota y el estado por defecto.
 */
final class RequestFingerprint {

    private RequestFingerprint() {
    }

    static String of(TransactionCommand c) {
        String canonical = String.join("|",
                c.type() == null ? "" : c.type().strip().toUpperCase(Locale.ROOT),
                c.date() == null ? "" : c.date().toString(),
                number(c.amount()),
                id(c.accountId()),
                c.status() == null || c.status().isBlank() ? "POSTED" : c.status().strip().toUpperCase(Locale.ROOT),
                id(c.toAccountId()),
                number(c.toAmount()),
                number(c.exchangeRate()),
                id(c.categoryId()),
                c.note() == null ? "" : c.note().strip(),
                id(c.projectId()),
                id(c.projectItemId()));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static String number(BigDecimal value) {
        if (value == null) {
            return "";
        }
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }

    private static String id(UUID id) {
        return id == null ? "" : id.toString();
    }
}
