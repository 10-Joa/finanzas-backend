package com.finanzas.recurring.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Un gasto o ingreso que se repite cada mes (gimnasio, luz, sueldo) o cada semana (medicinas). Es inmutable. {@code amount} está en la moneda de
 * la cuenta. {@code pending} es la próxima fecha sin generar; se conserva aunque la regla esté en pausa o haya
 * terminado. Lo que se muestra es {@link #nextRun()}.
 *
 * <p>Cada mes, o cada semana, se genera una sola vez: lo garantiza {@link #idempotencyKey()}, aunque {@code pending} no
 * se llegue a guardar.
 */
public record RecurringRule(UUID id, WorkspaceId workspaceId, String name, RuleType type, BigDecimal amount, boolean estimated,
                            UUID accountId, UUID categoryId, Integer dayOfMonth, DayOfWeek dayOfWeek, LocalDate startDate,
                            LocalDate endDate, boolean active, LocalDate pending) {

    public static final int MAX_NAME_LENGTH = 80;
    /** Los de una casa no llegan a unas decenas. El mismo tope que en una copia ({@code BackupTable}). */
    public static final int MAX_PER_SPACE = 200;
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2999;

    public RecurringRule {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(workspaceId, "workspaceId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(categoryId, "categoryId");
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(pending, "pending");
    }

    /**
     * Una regla nueva empieza, como pronto, en el mes o la semana en curso: una fecha de inicio antigua no llena el historial de
     * movimientos de años anteriores. {@code today} es «hoy» en el calendario del espacio.
     */
    public static RecurringRule create(WorkspaceId workspaceId, RuleDraft draft, LocalDate today) {
        return build(UUID.randomUUID(), workspaceId, draft, today);
    }

    /**
     * Reemplaza los datos editables; las fechas solo afectan a lo que falta generar. Al reactivarla sigue desde el mes en curso: los
     * meses en pausa no se recuperan. Adelantar un inicio que estaba en el futuro también vuelve al mes en curso. Si ese
     * mes ya se generó, sigue en el próximo. Con una semanal es igual, por semanas.
     *
     * <p>Al pasar de mensual a semanal, o al revés, sigue desde hoy: lo que ya pasó quedó anotado con el ritmo anterior. Si ese
     * mes ya se generó entero, las semanas empiezan en el siguiente.
     */
    public RecurringRule revise(RuleDraft draft, LocalDate today) {
        Schedule schedule = schedule();
        LocalDate current = schedule.periodOf(today);
        LocalDate period = schedule.periodOf(pending);
        boolean ahead = period.isAfter(current);
        boolean currentAlreadyGenerated = ahead && schedule.periodOf(schedule.firstFrom(current, startDate)).equals(current);
        if (schedule.weekly() != draft.schedule().weekly()) {
            LocalDate from = currentAlreadyGenerated && !schedule.weekly() ? period : today;
            return build(id, workspaceId, draft, from, from);
        }
        RecurringRule revised = build(id, workspaceId, draft, period);
        if (currentAlreadyGenerated) {
            return revised;
        }
        boolean resumed = nextRun() == null && revised.active();
        return ahead || resumed ? build(id, workspaceId, draft, current) : revised;
    }

    /** La próxima fecha en que generará un movimiento; null si está en pausa o ya terminó. */
    public LocalDate nextRun() {
        return active && (endDate == null || !pending.isAfter(endDate)) ? pending : null;
    }

    public boolean isDue(LocalDate today) {
        return nextRun() != null && !nextRun().isAfter(today);
    }

    public Schedule schedule() {
        return new Schedule(dayOfMonth, dayOfWeek);
    }

    /** La misma regla con el mes o la semana pendiente ya generados. */
    public RecurringRule advanced() {
        return new RecurringRule(id, workspaceId, name, type, amount, estimated, accountId, categoryId, dayOfMonth, dayOfWeek,
                startDate, endDate, active, schedule().after(pending));
    }

    /** Una por regla y mes, o por regla y semana. */
    public String idempotencyKey() {
        return keyPrefix() + schedule().periodKey(pending);
    }

    /** Con lo que empiezan las claves de todo lo que generó. */
    public String keyPrefix() {
        return "rule:" + id + ":";
    }

    public static void requireRoom(long existing) {
        if (existing >= MAX_PER_SPACE) {
            throw new BusinessRuleException("TOO_MANY_RULES", "Un espacio admite hasta " + MAX_PER_SPACE + " fijos. Borra los que ya no uses");
        }
    }

    private static RecurringRule build(UUID id, WorkspaceId workspaceId, RuleDraft d, LocalDate from) {
        return build(id, workspaceId, d, from, LocalDate.MIN);
    }

    /** {@code notBefore}: la próxima fecha no puede ser anterior, aunque caiga en el mismo mes o semana. */
    private static RecurringRule build(UUID id, WorkspaceId workspaceId, RuleDraft d, LocalDate from, LocalDate notBefore) {
        String name = cleanName(d.name());
        if (d.amount() == null) {
            throw new ValidationException("amount", "El monto es obligatorio");
        }
        if (d.amount().signum() <= 0) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        if (d.amount().compareTo(MAX_AMOUNT) > 0) {
            throw new ValidationException("amount", "El monto es demasiado grande");
        }
        Schedule schedule = d.schedule();
        if (d.startDate() == null) {
            throw new ValidationException("startDate", "La fecha de inicio es obligatoria");
        }
        requireYear(d.startDate(), "startDate");
        if (d.endDate() != null) {
            requireYear(d.endDate(), "endDate");
            if (d.endDate().isBefore(d.startDate())) {
                throw new ValidationException("endDate", "La fecha de fin no puede ser anterior a la de inicio");
            }
        }
        LocalDate earliest = d.startDate().isBefore(notBefore) ? notBefore : d.startDate();
        return new RecurringRule(id, workspaceId, name, d.type(), d.amount(), d.estimated(), d.accountId(), d.categoryId(),
                d.dayOfMonth(), d.dayOfWeek(), d.startDate(), d.endDate(), d.active(), schedule.firstFrom(from, earliest));
    }

    private static void requireYear(LocalDate date, String field) {
        if (date.getYear() < MIN_YEAR || date.getYear() > MAX_YEAR) {
            throw new ValidationException(field, "El año debe estar entre " + MIN_YEAR + " y " + MAX_YEAR);
        }
    }

    private static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            throw new ValidationException("name", "El nombre de la regla es obligatorio");
        }
        String clean = name.strip();
        if (clean.length() > MAX_NAME_LENGTH) {
            throw new ValidationException("name", "El nombre admite hasta " + MAX_NAME_LENGTH + " caracteres");
        }
        return clean;
    }
}
