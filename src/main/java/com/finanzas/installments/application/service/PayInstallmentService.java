package com.finanzas.installments.application.service;

import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.installments.application.port.in.PayInstallmentCommand;
import com.finanzas.installments.application.port.in.PayInstallmentUseCase;
import com.finanzas.installments.application.port.out.InstallmentPlanRepository;
import com.finanzas.installments.domain.Installment;
import com.finanzas.installments.domain.InstallmentPlan;
import com.finanzas.installments.domain.PaymentKeys;
import com.finanzas.ledger.api.AccountInfo;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.ledger.api.RegisteredTransaction;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.Money;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.ValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Lo pagado se reparte: hasta el capital de la cuota va a la tarjeta (transferencia, reduce la deuda) y lo que pase de ahí
 * es un egreso en «Intereses y comisiones». Los dos salen de la cuenta de origen. Así la deuda de la tarjeta termina en
 * cero al pagar la última cuota, también en un plan con interés.
 */
@Service
class PayInstallmentService implements PayInstallmentUseCase {

    private static final Logger log = LoggerFactory.getLogger(PayInstallmentService.class);

    private final InstallmentPlanRepository plans;
    private final LedgerFacade ledger;
    private final WorkspaceToday today;
    private final TransactionRunner tx;
    private final ChangeLog changes;

    PayInstallmentService(InstallmentPlanRepository plans, LedgerFacade ledger, WorkspaceToday today, TransactionRunner tx, ChangeLog changes) {
        this.plans = plans;
        this.ledger = ledger;
        this.today = today;
        this.tx = tx;
        this.changes = changes;
    }

    /** El egreso del interés se encuentra después por el movimiento del pago: si ese se borra, este también. */
    static String interestKey(UUID paymentTransactionId) {
        return PaymentKeys.INTEREST + paymentTransactionId;
    }

    static Mono<UUID> interestCategory(LedgerFacade ledger, WorkspaceAccess access) {
        return ledger.expenseCategoryNamed(access, "Intereses y comisiones", "Interest and fees");
    }

    /** «Celular · cuota 2 de 6», para la nota del movimiento. */
    static String label(Language language, InstallmentPlan plan, int number) {
        return plan.description() + language.pick(" · cuota ", " · installment ") + number + language.pick(" de ", " of ") + plan.installments().size();
    }

    static String interestNote(Language language, String label) {
        return language.pick("Intereses · ", "Interest · ") + label;
    }

    @Override
    public Mono<Installment> pay(WorkspaceAccess access, UUID planId, int number, PayInstallmentCommand command) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.EDITOR);
            if (command.actualAmount() == null) {
                throw new ValidationException("actualAmount", "El monto pagado es obligatorio");
            }
            return sourceAccount(access, command.fromAccountId()).flatMap(from -> payDate(access, command).flatMap(date ->
                            tx.inTransaction(plans.findByIdForUpdate(access.workspaceId(), planId)
                                    .switchIfEmpty(Mono.error(() -> new NotFoundException("El plan de cuotas")))
                                    .zipWith(RequestLanguage.current())
                                    .flatMap(found -> payLocked(access, found.getT1(), number, command, from, date, found.getT2())))))
                    .doOnSuccess(paid -> log.info("Cuota pagada user={} workspace={} plan={} cuota={} movimiento={}",
                            access.userId().value(), access.workspaceId().value(), planId, number, paid.paymentTransactionId()));
        });
    }

    private Mono<Installment> payLocked(WorkspaceAccess access, InstallmentPlan plan, int number, PayInstallmentCommand command,
                                        AccountInfo from, LocalDate date, Language language) {
        Installment installment = plan.payable(number);
        Money actual = new Money(command.actualAmount(), plan.principal().currency());
        if (!actual.isPositive()) {
            throw new BusinessRuleException("AMOUNT_MUST_BE_POSITIVE", "El monto debe ser mayor que cero");
        }
        Money toCard = installment.toCard(actual);
        String label = label(language, plan, number);
        return rateToSource(access, plan.principal().currency(), from.currency(), command.exchangeRate(), date).flatMap(rate -> {
            boolean sameCurrency = from.currency().equals(plan.principal().currency());
            Money leaving = sameCurrency ? actual : actual.convertTo(from.currency(), rate);
            Money transferred = sameCurrency ? toCard : toCard.convertTo(from.currency(), rate);
            Money interest = leaving.minus(transferred);
            return ledger.registerTransfer(access, date, transferred.amount(), from.id(), plan.cardAccountId(),
                            sameCurrency ? null : toCard.amount(), noteOr(command.note(), label), null,
                            PaymentKeys.PAYMENT + UUID.randomUUID())
                    .flatMap(payment -> registerInterest(access, date, interest, from.id(), interestNote(language, label), payment)
                            .then(Mono.defer(() -> {
                                InstallmentPlan updated = plan.pay(number, actual, payment.id());
                                return plans.savePayment(updated, number)
                                        .then(Mono.defer(() -> changes.record(access.workspaceId(), access.userId(), "installment_plan",
                                                plan.id(), "PAY", Map.of("description", Map.of("after", plan.description()),
                                                        "cardAccountId", Map.of("after", plan.cardAccountId().toString()),
                                                        "installment", Map.of("after", number),
                                                        "actualAmount", Map.of("after", actual.amount())))))
                                        .thenReturn(updated.installments().get(number - 1));
                            })));
        });
    }

    private Mono<Void> registerInterest(WorkspaceAccess access, LocalDate date, Money interest, UUID fromAccountId, String note,
                                        RegisteredTransaction payment) {
        if (!interest.isPositive()) {
            return Mono.empty();
        }
        return interestCategory(ledger, access)
                // El tipo de cambio a la moneda base, si hizo falta, es el mismo que el de la transferencia.
                .flatMap(category -> ledger.registerScheduled(access, new NewTransaction("EXPENSE", date, interest.amount(),
                        fromAccountId, null, null, payment.exchangeRate(), category, note, null, null, null), interestKey(payment.id())))
                .then();
    }

    private Mono<AccountInfo> sourceAccount(WorkspaceAccess access, UUID accountId) {
        if (accountId == null) {
            throw new ValidationException("fromAccountId", "La cuenta de origen es obligatoria");
        }
        return ledger.findAccount(access, accountId)
                .filter(account -> !account.archived())
                .switchIfEmpty(Mono.error(() -> new ValidationException("fromAccountId",
                        "La cuenta no existe en este espacio o está archivada")));
    }

    private Mono<LocalDate> payDate(WorkspaceAccess access, PayInstallmentCommand command) {
        return command.date() == null ? today.in(access.workspaceId()) : Mono.just(command.date());
    }

    /** Unidades de la moneda de la cuenta de origen por 1 de la tarjeta; 1 si es la misma. */
    private Mono<BigDecimal> rateToSource(WorkspaceAccess access, Currency card, Currency source, BigDecimal given, LocalDate date) {
        if (card.equals(source)) {
            return Mono.just(BigDecimal.ONE);
        }
        if (given != null) {
            return given.signum() > 0 ? Mono.just(given)
                    : Mono.error(new ValidationException("exchangeRate", "El tipo de cambio debe ser mayor que cero"));
        }
        return ledger.findExchangeRate(access, card, source, date)
                .switchIfEmpty(Mono.error(() -> new BusinessRuleException("EXCHANGE_RATE_REQUIRED",
                        "La tarjeta y la cuenta tienen monedas distintas: indica el tipo de cambio")));
    }

    private static String noteOr(String note, String fallback) {
        return note == null || note.isBlank() ? fallback : note;
    }
}
