package com.finanzas.installments.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Una compra con tarjeta que se paga en cuotas mensuales. Es inmutable. Los montos están en la moneda de la tarjeta. La
 * compra es UN egreso en la tarjeta; cada cuota pagada es una transferencia hacia ella, no un gasto nuevo.
 */
public record InstallmentPlan(UUID id, WorkspaceId workspaceId, UUID cardAccountId, String description,
                              UUID purchaseTransactionId, Money principal, InterestType interestType, BigDecimal annualRate,
                              LocalDate firstDueDate, List<Installment> installments) {

    public static final int MAX_DESCRIPTION_LENGTH = 120;
    public static final int MAX_INSTALLMENTS = 120;
    /** Listarlos calcula el calendario de cada uno. El mismo tope que en una copia ({@code BackupTable}). */
    public static final int MAX_PER_SPACE = 500;
    private static final BigDecimal MAX_RATE = BigDecimal.TEN;
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2900;

    public InstallmentPlan {
        installments = List.copyOf(installments);
    }

    public static InstallmentPlan create(WorkspaceId workspaceId, PlanDraft d) {
        String description = cleanDescription(d.description());
        if (!d.principal().isPositive()) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        if (d.installmentsCount() == null || d.installmentsCount() < 1 || d.installmentsCount() > MAX_INSTALLMENTS) {
            throw new ValidationException("installmentsCount", "El número de cuotas debe estar entre 1 y " + MAX_INSTALLMENTS);
        }
        requireRate(d.interestType(), d.annualRate());
        if (d.firstDueDate() == null) {
            throw new ValidationException("firstDueDate", "El primer vencimiento es obligatorio");
        }
        if (d.firstDueDate().getYear() < MIN_YEAR || d.firstDueDate().getYear() > MAX_YEAR) {
            throw new ValidationException("firstDueDate", "El año debe estar entre " + MIN_YEAR + " y " + MAX_YEAR);
        }
        requireEstimate(d);
        List<Installment> installments = new ArrayList<>();
        for (ScheduleGenerator.Share share : ScheduleGenerator.generate(d.principal(), d.installmentsCount(), d.annualRate())) {
            int number = installments.size() + 1;
            installments.add(Installment.pending(number, d.firstDueDate().plusMonths(number - 1L),
                    d.estimatedInstallment() == null ? share.total() : d.estimatedInstallment(), share.principal()));
        }
        return new InstallmentPlan(UUID.randomUUID(), workspaceId, d.cardAccountId(), description, null, d.principal(),
                d.interestType(), d.annualRate(), d.firstDueDate(), installments);
    }

    public static void requireRoom(long existing) {
        if (existing >= MAX_PER_SPACE) {
            throw new BusinessRuleException("TOO_MANY_PLANS", "Un espacio admite hasta " + MAX_PER_SPACE + " planes de cuotas");
        }
    }

    public InstallmentPlan withPurchase(UUID transactionId) {
        return new InstallmentPlan(id, workspaceId, cardAccountId, description, transactionId, principal, interestType,
                annualRate, firstDueDate, installments);
    }

    /** Se deriva de las cuotas: terminado cuando no queda ninguna pendiente. */
    public PlanStatus status() {
        return installments.stream().anyMatch(Installment::isPending) ? PlanStatus.ACTIVE : PlanStatus.DONE;
    }

    /** Capital de las cuotas pendientes, sin su interés. */
    public Money pendingPrincipal() {
        return installments.stream().filter(Installment::isPending).map(Installment::principal)
                .reduce(Money.zero(principal.currency()), Money::plus);
    }

    /** La cuota con ese número si se puede pagar; si no existe, 404; si ya está pagada, 409. */
    public Installment payable(int number) {
        Installment installment = installment(number);
        if (installment.isPaid()) {
            throw new ConflictException("INSTALLMENT_ALREADY_PAID", "La cuota ya está pagada");
        }
        return installment;
    }

    public InstallmentPlan pay(int number, Money actual, UUID transactionId) {
        return with(payable(number).paid(actual, transactionId));
    }

    /** Pagada dentro del pago de la tarjeta, o solo marcada: no tiene un movimiento propio. */
    public InstallmentPlan mark(int number, Money actual, UUID cardPaymentId, UUID interestId) {
        return with(payable(number).marked(actual, cardPaymentId, interestId));
    }

    public InstallmentPlan reopen(int number) {
        Installment installment = installment(number);
        if (installment.paidSeparately()) {
            throw new ConflictException("INSTALLMENT_PAID_SEPARATELY",
                    "Esta cuota tiene su propio pago. Para deshacerla, borra ese movimiento");
        }
        return with(installment.reopened());
    }

    public Installment installment(int number) {
        return installments.stream().filter(i -> i.number() == number).findFirst()
                .orElseThrow(() -> new NotFoundException("La cuota"));
    }

    private InstallmentPlan with(Installment changed) {
        return new InstallmentPlan(id, workspaceId, cardAccountId, description, purchaseTransactionId, principal, interestType,
                annualRate, firstDueDate, installments.stream().map(i -> i.number() == changed.number() ? changed : i).toList());
    }

    public void requireDeletable() {
        if (installments.stream().anyMatch(Installment::isPaid)) {
            throw new ConflictException("PLAN_HAS_PAYMENTS", "El plan ya tiene cuotas pagadas y no se puede borrar");
        }
    }

    private static void requireRate(InterestType type, BigDecimal rate) {
        if (type == InterestType.NONE) {
            if (rate != null) {
                throw new ValidationException("annualRate", "La tasa solo se usa con interestType RATE");
            }
            return;
        }
        if (rate == null) {
            throw new ValidationException("annualRate", "La tasa anual es obligatoria con interestType RATE");
        }
        if (rate.signum() < 0 || rate.compareTo(MAX_RATE) > 0) {
            throw new ValidationException("annualRate", "La tasa va como decimal entre 0 y 10 (0.24 = 24 %)");
        }
    }

    /** La cuota aproximada incluye el capital: menos que capital ÷ cuotas sería un error al escribirla. */
    private static void requireEstimate(PlanDraft d) {
        if (d.estimatedInstallment() == null) {
            return;
        }
        if (d.interestType() == InterestType.RATE) {
            throw new ValidationException("estimatedInstallment", "Indica la tasa o la cuota aproximada, no las dos");
        }
        BigDecimal minimum = d.principal().amount().divide(BigDecimal.valueOf(d.installmentsCount()), RoundingMode.DOWN);
        if (d.estimatedInstallment().amount().compareTo(minimum) < 0) {
            throw new ValidationException("estimatedInstallment", "La cuota aproximada no cubre el capital: debe ser al menos "
                    + minimum.toPlainString());
        }
    }

    private static String cleanDescription(String description) {
        if (description == null || description.isBlank()) {
            throw new ValidationException("description", "La descripción es obligatoria");
        }
        String clean = description.strip();
        if (clean.length() > MAX_DESCRIPTION_LENGTH) {
            throw new ValidationException("description", "La descripción admite hasta " + MAX_DESCRIPTION_LENGTH + " caracteres");
        }
        return clean;
    }
}
