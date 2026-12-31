package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Cuenta del espacio (efectivo, ahorro, tarjeta de crédito o un tipo propio). El nombre es libre. Es inmutable: cada cambio
 * devuelve otra cuenta. Todas las reglas que no necesitan consultar otras cosas viven aquí; las que sí (nombre repetido,
 * movimientos, uso en otros módulos) las orquesta el caso de uso.
 *
 * <p>{@code mainCardId} solo está en la segunda moneda de una tarjeta: es la cuenta principal, de la que toma el nombre, el
 * corte, el pago y el límite.
 */
public record Account(UUID id, WorkspaceId workspaceId, String name, AccountType type, UUID customTypeId,
                      Money openingBalance, boolean archived, String paymentUrl, Integer closingDay, Integer dueDay, Money creditLimit,
                      UUID mainCardId) {

    public static final int MAX_NAME_LENGTH = 80;
    public static final int MAX_URL_LENGTH = 500;
    /** Lo que cabe en numeric(14,2). */
    static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(openingBalance, "openingBalance");
        name = cleanName(name);
        paymentUrl = cleanPaymentUrl(paymentUrl);
        requireWithinLimit(openingBalance, "openingBalance");
        requireDay(closingDay, "closingDay");
        requireDay(dueDay, "dueDay");
        if (creditLimit != null) {
            if (!creditLimit.currency().equals(openingBalance.currency())) {
                throw new IllegalArgumentException("El límite debe estar en la moneda de la cuenta");
            }
            if (creditLimit.isNegative()) {
                throw new ValidationException("creditLimit", "El límite de crédito no puede ser negativo");
            }
            requireWithinLimit(creditLimit, "creditLimit");
        }
        if (type == AccountType.CUSTOM && customTypeId == null) {
            throw new ValidationException("customTypeId", "Indica cuál de tus tipos de cuenta es");
        }
        if (type != AccountType.CUSTOM && customTypeId != null) {
            throw new ValidationException("customTypeId", "Solo se acepta si el tipo es CUSTOM");
        }
        if (!type.isCreditCard() && (closingDay != null || dueDay != null || creditLimit != null)) {
            throw new BusinessRuleException("CARD_FIELDS_NOT_ALLOWED",
                    "El día de corte, el día de pago y el límite solo se aceptan en tarjetas de crédito");
        }
        if (mainCardId != null && (!type.isCreditCard() || closingDay != null || dueDay != null || creditLimit != null)) {
            throw new IllegalArgumentException("La segunda moneda de una tarjeta no tiene fechas ni límite propios");
        }
    }

    public static Account create(WorkspaceId workspaceId, String name, AccountType type, UUID customTypeId,
                                 Money openingBalance, String paymentUrl, Integer closingDay, Integer dueDay, Money creditLimit) {
        return new Account(UUID.randomUUID(), workspaceId, name, type, customTypeId, openingBalance, false, paymentUrl,
                closingDay, dueDay, creditLimit, null);
    }

    /** La cuenta donde van las compras de una tarjeta en otra moneda. */
    public static Account extraCurrency(Account card, Money openingBalance) {
        if (!card.isCreditCard() || card.mainCardId != null) {
            throw new IllegalArgumentException("Solo una tarjeta de crédito acepta una segunda moneda");
        }
        if (openingBalance.currency().equals(card.currency())) {
            throw new ValidationException("currency", "Elige una moneda distinta de la de la tarjeta");
        }
        return new Account(UUID.randomUUID(), card.workspaceId, card.name, AccountType.CREDIT_CARD, null, openingBalance, false, null,
                null, null, null, card.id);
    }

    /** Reemplaza los datos editables (PUT); conserva id, espacio y si está archivada. */
    public Account withChanges(String newName, AccountType newType, UUID newCustomTypeId, Money newOpeningBalance,
                               String newPaymentUrl, Integer newClosingDay, Integer newDueDay, Money newCreditLimit) {
        return new Account(id, workspaceId, newName, newType, newCustomTypeId, newOpeningBalance, archived, newPaymentUrl,
                newClosingDay, newDueDay, newCreditLimit, mainCardId);
    }

    public Account archive() {
        return new Account(id, workspaceId, name, type, customTypeId, openingBalance, true, paymentUrl, closingDay, dueDay,
                creditLimit, mainCardId);
    }

    public Account reactivate() {
        return new Account(id, workspaceId, name, type, customTypeId, openingBalance, false, paymentUrl, closingDay, dueDay,
                creditLimit, mainCardId);
    }

    public Account withOpeningBalance(Money newOpeningBalance) {
        return withChanges(name, type, customTypeId, newOpeningBalance, paymentUrl, closingDay, dueDay, creditLimit);
    }

    /** La segunda moneda de una tarjeta se llama siempre como ella. */
    public Account named(String newName) {
        return withChanges(newName, type, customTypeId, openingBalance, paymentUrl, closingDay, dueDay, creditLimit);
    }

    public Currency currency() {
        return openingBalance.currency();
    }

    public boolean isCreditCard() {
        return type.isCreditCard();
    }

    /**
     * Cambiar la moneda de una cuenta con movimientos, o que deje de ser tarjeta o pase a serlo, los dejaría inconsistentes:
     * se prohíbe. Entre los demás tipos sí se puede: son solo una etiqueta.
     */
    public boolean changesCurrencyOrCard(Account other) {
        return !currency().equals(other.currency()) || isCreditCard() != other.isCreditCard();
    }

    /** Dos cuentas pueden llamarse igual si se distinguen por el tipo o la moneda, como en el índice único de la base. */
    public boolean looksLike(Account other) {
        return nameKey(name).equals(nameKey(other.name)) && type == other.type
                && Objects.equals(customTypeId, other.customTypeId) && currency().equals(other.currency());
    }

    /** Clave para comparar nombres sin distinguir mayúsculas, igual que el índice único de la base. */
    public static String nameKey(String name) {
        return name.strip().toLowerCase(Locale.ROOT);
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre de la cuenta es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("name", "El nombre admite hasta " + MAX_NAME_LENGTH + " caracteres");
        }
        return clean;
    }

    /**
     * El enlace al banco se muestra como botón «Abrir banco»: solo se aceptan http y https para que nadie guarde un
     * esquema peligroso (por ejemplo javascript:). Un valor vacío, o el prefijo solo («https://»), se toma como «sin enlace».
     */
    private static String cleanPaymentUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        String clean = url.strip();
        if (clean.equalsIgnoreCase("http://") || clean.equalsIgnoreCase("https://")) {
            return null;
        }
        if (clean.length() > MAX_URL_LENGTH) {
            throw new ValidationException("paymentUrl", "El enlace admite hasta " + MAX_URL_LENGTH + " caracteres");
        }
        try {
            URI uri = new URI(clean);
            String scheme = uri.getScheme();
            boolean web = scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"));
            if (!web || uri.getHost() == null) {
                throw new ValidationException("paymentUrl", "El enlace debe empezar con http:// o https://");
            }
        } catch (URISyntaxException e) {
            throw new ValidationException("paymentUrl", "El enlace no es válido");
        }
        return clean;
    }

    private static void requireDay(Integer day, String field) {
        if (day != null && (day < 1 || day > 31)) {
            throw new ValidationException(field, "El día debe estar entre 1 y 31");
        }
    }

    private static void requireWithinLimit(Money money, String field) {
        if (money.amount().abs().compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException(field, "El monto es demasiado grande");
        }
    }
}
