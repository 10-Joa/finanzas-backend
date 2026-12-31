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
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Registra en ledger los movimientos de las reglas que ya tocan. No necesita bloqueos: la clave de idempotencia (una por
 * regla y mes o semana, con índice único) impide duplicar aunque corran dos instancias o el proceso se corte entre registrar el
 * movimiento y guardar el avance; y el avance solo se guarda si nadie más lo movió.
 *
 * <p>Va espacio por espacio y con topes, para que uno con mucho atraso no deje a los demás sin sus gastos fijos. Lo que no
 * quepa sigue en la próxima ejecución.
 */
@Service
class GenerateDueTransactionsService implements GenerateDueTransactionsUseCase {

    private static final Logger log = LoggerFactory.getLogger(GenerateDueTransactionsService.class);

    static final int MAX_PERIODS_PER_RULE = 12;
    private static final int SPACES_AT_ONCE = 100;

    private final RecurringRuleRepository rules;
    private final LedgerFacade ledger;
    private final WorkspaceSettingsProvider settings;
    private final WorkspaceOwnerAccess owners;
    private final Clock clock;
    /** Último fallo avisado de cada regla, para no repetir el mismo aviso en cada ejecución. */
    private final Map<UUID, String> reported = new ConcurrentHashMap<>();
    /** El último espacio atendido, si la ejecución se cortó a la mitad: la siguiente continúa ahí. Vacío: desde el principio. */
    private final AtomicReference<WorkspaceId> last = new AtomicReference<>();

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
        return Mono.defer(() -> nextSpaces(clock.instant().atOffset(ZoneOffset.ofHours(14)).toLocalDate(), 0));
    }

    private Mono<Integer> nextSpaces(LocalDate limit, int done) {
        return rules.findWorkspacesWithDue(limit, last.get(), SPACES_AT_ONCE).collectList().flatMap(spaces -> {
            if (spaces.isEmpty()) {
                last.set(null);
                return Mono.just(done);
            }
            return Flux.fromIterable(spaces).concatMap(space -> {
                last.set(space);
                return rules.findDue(space, limit, RecurringRule.MAX_PER_SPACE).collectList();
            }).concatMap(due -> Flux.fromIterable(due).concatMap(this::process)).reduce(done, Integer::sum)
                    .flatMap(total -> nextSpaces(limit, total));
        });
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

    /** Un movimiento por cada mes o semana de atraso, en orden, hasta llegar a hoy o al tope de esta ejecución. */
    private Mono<Integer> catchUp(WorkspaceAccess owner, RecurringRule rule, LocalDate today, int done) {
        if (!rule.isDue(today)) {
            reported.remove(rule.id());
            return Mono.just(done);
        }
        if (done >= MAX_PERIODS_PER_RULE) {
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
