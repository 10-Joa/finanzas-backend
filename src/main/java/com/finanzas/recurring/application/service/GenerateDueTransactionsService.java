package com.finanzas.recurring.application.service;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceOwnerAccess;
import com.finanzas.identity.api.WorkspaceSettingsProvider;
import com.finanzas.ledger.api.LedgerFacade;
import com.finanzas.ledger.api.NewTransaction;
import com.finanzas.recurring.application.port.in.GenerateDueTransactionsUseCase;
import com.finanzas.recurring.application.port.out.RecurringRuleRepository;
import com.finanzas.recurring.domain.RecurringRule;
import com.finanzas.shared.application.EventMetadata;
import com.finanzas.shared.domain.ConflictException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Registra en ledger los movimientos de las reglas que ya tocan. No necesita bloqueos: la clave de idempotencia (una por
 * regla y mes, con índice único) impide duplicar aunque corran dos instancias o el proceso se corte entre registrar el
 * movimiento y guardar el avance; y el avance solo se guarda si nadie más lo movió.
 */
@Service
class GenerateDueTransactionsService implements GenerateDueTransactionsUseCase {

    private static final Logger log = LoggerFactory.getLogger(GenerateDueTransactionsService.class);

    private final RecurringRuleRepository rules;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final WorkspaceOwnerAccess owners;
    private final Clock clock;
    /** Último fallo avisado de cada regla, para no repetir el mismo aviso en cada ejecución. */
    private final Map<UUID, String> reported = new ConcurrentHashMap<>();

    GenerateDueTransactionsService(RecurringRuleRepository rules, LedgerFacade ledger, WorkspaceSettingsProvider settings,
                                   WorkspaceOwnerAccess owners, Clock clock) {
        this.rules = rules;
        this.ledger = ledger;
        this.settings = settings;
        this.owners = owners;
        this.clock = clock;
    }

    /** Trae lo que ya toca en la zona más adelantada del mundo (UTC+14) y después comprueba el «hoy» de cada espacio. */
    @Override
    public Mono<Integer> generateDue() {
        return Mono.defer(() -> rules.findDue(clock.instant().atOffset(ZoneOffset.ofHours(14)).toLocalDate()).collectList())
                .flatMapIterable(due -> due)
                .concatMap(this::process)
                .reduce(0, Integer::sum);
    }

    private Mono<Integer> process(RecurringRule rule) {
        return settings.find(rule.workspaceId())
                .flatMap(ws -> {
                    LocalDate today = clock.instant().atZone(ws.timezone()).toLocalDate();
                    return rule.isDue(today)
                            ? owners.ownerOf(rule.workspaceId()).flatMap(owner -> catchUp(owner, rule, today, 0)
                                    .contextWrite(ctx -> EventMetadata.write(ctx, owner.userId(), owner.workspaceId())))
                            : Mono.just(0);
                })
                .defaultIfEmpty(0)
                .onErrorResume(error -> {
                    report(rule, error);
                    return Mono.just(0);
                });
    }

    /** Un movimiento por cada mes atrasado, en orden, hasta llegar a hoy. */
    private Mono<Integer> catchUp(WorkspaceAccess owner, RecurringRule rule, LocalDate today, int done) {
        if (!rule.isDue(today)) {
            reported.remove(rule.id());
            return Mono.just(done);
        }
        RecurringRule next = rule.advanced();
        return register(owner, rule)
                .then(Mono.defer(() -> rules.advance(rule, next.pending())))
                .flatMap(saved -> saved ? catchUp(owner, next, today, done + 1) : Mono.just(done));
    }

    private Mono<Void> register(WorkspaceAccess owner, RecurringRule rule) {
        NewTransaction movement = new NewTransaction(rule.type().name(), rule.pending(), rule.amount(), rule.accountId(), null,
                null, null, rule.categoryId(), rule.name(), null, null, rule.estimated() ? "PLANNED" : "POSTED");
        return ledger.registerScheduled(owner, movement, rule.idempotencyKey())
                .doOnNext(saved -> log.info("Movimiento recurrente workspace={} regla={} movimiento={} fecha={} estado={}",
                        rule.workspaceId().value(), rule.id(), saved.id(), saved.date(), saved.status()))
                .then()
                // Ese mes ya se generó con otros datos (la regla se editó después): no se genera otra vez.
                .onErrorResume(ConflictException.class, error -> "IDEMPOTENCY_KEY_REUSED".equals(error.code())
                        ? Mono.empty() : Mono.error(error));
    }

    /** La regla queda pendiente y se reintenta en la próxima ejecución (por ejemplo, cuando haya tipo de cambio). */
    private void report(RecurringRule rule, Throwable error) {
        String reason = error.toString();
        if (!reason.equals(reported.put(rule.id(), reason))) {
            log.warn("No se pudo generar el movimiento recurrente workspace={} regla={} fecha={}: {}",
                    rule.workspaceId().value(), rule.id(), rule.pending(), reason);
        }
    }
}
