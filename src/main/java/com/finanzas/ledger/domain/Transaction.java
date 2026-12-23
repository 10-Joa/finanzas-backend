package com.finanzas.ledger.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Currency;
import java.util.Objects;
import java.util.UUID;

/**
 * Un movimiento de dinero: ingreso, egreso o transferencia. Es el ÚNICO registro de dinero: pagos de proyecto, aportes
 * de ahorro y cuotas son este mismo movimiento. Es inmutable; las reglas viven en {@link #register} y {@link #revise}.
 *
 * <p>{@code amount} está en la moneda de la cuenta de origen y es siempre positivo (el signo lo da el tipo).
 * {@code exchangeRate} y {@code amountBase} son la FOTO del cambio al registrar (solo si la cuenta no está en la
 * moneda base): los reportes no cambian aunque el tipo de cambio cambie después. {@code amountBase} es un número en la
 * moneda base del espacio AL REGISTRAR; la base de datos no guarda cuál era, por eso no es un {@link Money}.
 */
public record Transaction(UUID id, WorkspaceId workspaceId, LocalDate date, TransactionType type, TransactionStatus status,
                          Money amount, UUID accountId, UUID toAccountId, Money toAmount, BigDecimal exchangeRate,
                          BigDecimal amountBase, UUID categoryId, String note, UUID projectId, UUID projectItemId,
                          UserId createdBy, Instant createdAt, int version, Idempotency idempotency) {

    public static final int MAX_NOTE_LENGTH = 500;
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2200;
    private static final int RATE_SCALE = 8;
    private static final BigDecimal MAX_RATE = new BigDecimal("9999999999");

    public Transaction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(createdBy, "createdBy");
        Objects.requireNonNull(createdAt, "createdAt");
    }

    /** Registra un movimiento nuevo. {@code today} es «hoy» en el calendario del espacio; {@code base} su moneda base. */
    public static Transaction register(TransactionDraft draft, WorkspaceId workspaceId, UserId createdBy, Instant now,
                                       LocalDate today, Currency base, Idempotency idempotency) {
        Built built = build(draft, today, base);
        return new Transaction(UUID.randomUUID(), workspaceId, draft.date(), draft.type(), built.status(), built.amount(),
                draft.account().id(), built.toAccountId(), built.toAmount(), built.rate(), built.amountBase(),
                built.categoryId(), built.note(), draft.projectId(), draft.projectItemId(), createdBy,
                now.truncatedTo(ChronoUnit.MICROS), 0, idempotency);
    }

    /** Reemplaza los datos editables (PUT) pasando de nuevo por TODAS las reglas; conserva id, autor, creación e idempotencia. */
    public Transaction revise(TransactionDraft draft, LocalDate today, Currency base) {
        Built built = build(draft, today, base);
        return new Transaction(id, workspaceId, draft.date(), draft.type(), built.status(), built.amount(),
                draft.account().id(), built.toAccountId(), built.toAmount(), built.rate(), built.amountBase(),
                built.categoryId(), built.note(), draft.projectId(), draft.projectItemId(), createdBy, createdAt,
                version + 1, idempotency);
    }

    /**
     * Confirma un movimiento pendiente. Si su fecha aún no llegó, cuenta desde hoy (un movimiento real no puede tener
     * fecha futura); si ya pasó, conserva su fecha. Si el monto real cambió, se edita antes con {@link #revise}.
     */
    public Transaction confirm(LocalDate today) {
        if (status != TransactionStatus.PLANNED) {
            throw new BusinessRuleException("TRANSACTION_NOT_PLANNED", "El movimiento ya está confirmado");
        }
        LocalDate effective = date.isAfter(today) ? today : date;
        return new Transaction(id, workspaceId, effective, type, TransactionStatus.POSTED, amount, accountId, toAccountId,
                toAmount, exchangeRate, amountBase, categoryId, note, projectId, projectItemId, createdBy, createdAt,
                version + 1, idempotency);
    }

    public boolean isPosted() {
        return status == TransactionStatus.POSTED;
    }

    private record Built(TransactionStatus status, Money amount, UUID toAccountId, Money toAmount, BigDecimal rate,
                         BigDecimal amountBase, UUID categoryId, String note) {
    }

    private static Built build(TransactionDraft d, LocalDate today, Currency base) {
        Objects.requireNonNull(d.account(), "account");
        if (d.date() == null) {
            throw new ValidationException("date", "La fecha es obligatoria");
        }
        if (d.date().getYear() < MIN_YEAR || d.date().getYear() > MAX_YEAR) {
            throw new ValidationException("date", "El año debe estar entre " + MIN_YEAR + " y " + MAX_YEAR);
        }
        TransactionStatus status = d.status() == null ? TransactionStatus.POSTED : d.status();
        if (status == TransactionStatus.POSTED && d.date().isAfter(today)) {
            throw new ValidationException("date", "Un movimiento ya realizado no puede tener fecha futura; márcalo como pendiente");
        }
        Money amount = positive(d.amount(), d.account().currency(), "amount");
        String note = cleanNote(d.note());
        if (d.projectItemId() != null && d.projectId() == null) {
            throw new ValidationException("projectItemId", "El trabajo del proyecto exige indicar el proyecto");
        }

        UUID toAccountId = null;
        Money toAmount = null;
        UUID categoryId = null;
        if (d.type().isTransfer()) {
            if (d.toAccount() == null) {
                throw new ValidationException("toAccountId", "La transferencia exige la cuenta de destino");
            }
            if (d.category() != null) {
                throw new ValidationException("categoryId", "Las transferencias no llevan categoría");
            }
            if (d.toAccount().id().equals(d.account().id())) {
                throw new BusinessRuleException("TRANSFER_SAME_ACCOUNT", "El origen y el destino no pueden ser la misma cuenta");
            }
            toAccountId = d.toAccount().id();
            if (!d.toAccount().currency().equals(d.account().currency())) {
                if (d.toAmount() == null) {
                    throw new BusinessRuleException("TO_AMOUNT_REQUIRED",
                            "Una transferencia entre monedas distintas exige el monto que entra en la cuenta destino");
                }
                toAmount = positive(d.toAmount(), d.toAccount().currency(), "toAmount");
            }
        } else {
            if (d.category() == null) {
                throw new ValidationException("categoryId", "Los ingresos y egresos exigen una categoría");
            }
            if (d.toAccount() != null) {
                throw new ValidationException("toAccountId", "Solo las transferencias llevan cuenta de destino");
            }
            if (d.toAmount() != null) {
                throw new ValidationException("toAmount", "Solo las transferencias llevan monto de destino");
            }
            if (d.category().kind() != d.type().categoryKind()) {
                throw new BusinessRuleException("CATEGORY_KIND_MISMATCH", "La categoría no es del tipo del movimiento");
            }
            categoryId = d.category().id();
        }

        BigDecimal rate = null;
        BigDecimal amountBase = null;
        if (!d.account().currency().equals(base)) {
            if (d.exchangeRate() == null) {
                throw new BusinessRuleException("EXCHANGE_RATE_REQUIRED",
                        "No hay tipo de cambio para " + d.account().currency().getCurrencyCode() + "; indícalo o guárdalo antes");
            }
            rate = cleanRate(d.exchangeRate());
            amountBase = amount.convertTo(base, rate).amount();
            if (amountBase.compareTo(Account.MAX_AMOUNT) > 0) {
                throw new ValidationException("amount", "El monto es demasiado grande en la moneda del espacio");
            }
        }
        return new Built(status, amount, toAccountId, toAmount, rate, amountBase, categoryId, note);
    }

    /** Monto mayor que cero en la moneda dada (422 AMOUNT_MUST_BE_POSITIVE) y que quepa en la base. */
    private static Money positive(BigDecimal value, Currency currency, String field) {
        if (value == null) {
            throw new ValidationException(field, "El monto es obligatorio");
        }
        if (value.signum() <= 0) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        Money money = new Money(value, currency);
        if (money.amount().compareTo(Account.MAX_AMOUNT) > 0) {
            throw new ValidationException(field, "El monto es demasiado grande");
        }
        if (money.isZero()) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        return money;
    }

    private static BigDecimal cleanRate(BigDecimal rate) {
        if (rate.signum() <= 0) {
            throw new ValidationException("exchangeRate", "El tipo de cambio debe ser mayor que cero");
        }
        if (rate.compareTo(MAX_RATE) > 0) {
            throw new ValidationException("exchangeRate", "El tipo de cambio es demasiado grande");
        }
        BigDecimal scaled = rate.setScale(RATE_SCALE, RoundingMode.HALF_UP);
        if (scaled.signum() <= 0) {
            throw new ValidationException("exchangeRate", "El tipo de cambio es demasiado pequeño");
        }
        return scaled;
    }

    private static String cleanNote(String note) {
        if (note == null || note.isBlank()) {
            return null;
        }
        String clean = note.strip();
        if (clean.length() > MAX_NOTE_LENGTH) {
            throw new ValidationException("note", "La nota admite hasta " + MAX_NOTE_LENGTH + " caracteres");
        }
        return clean;
    }
}
