package com.finanzas.backups.application.service;

import com.finanzas.backups.application.port.in.BackupUseCase;
import com.finanzas.backups.application.port.out.BackupFiles;
import com.finanzas.backups.application.port.out.BackupStore;
import com.finanzas.backups.domain.Backup;
import com.finanzas.backups.domain.BackupTable;
import com.finanzas.identity.api.RoleGuard;
import com.finanzas.identity.api.VerifiedEmail;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.identity.api.WorkspaceRestoration;
import com.finanzas.identity.api.WorkspaceRole;
import com.finanzas.shared.application.ChangeLog;
import com.finanzas.shared.application.RequestLimiter;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.application.Turns;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.TooManyRequestsException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;

/**
 * Cargar una copia crea siempre un espacio nuevo, con ids nuevos: nada de lo que ya existe se toca. Si sustituye a otro, ese
 * queda por eliminarse con los días de siempre para arrepentirse. O se guarda todo o no se guarda nada.
 */
@Service
class BackupService implements BackupUseCase {

    private static final Logger log = LoggerFactory.getLogger(BackupService.class);
    private static final Scheduler LOADING = Schedulers.newBoundedElastic(2, 50, "copias", 60, true);
    /** Copias a la vez, entre todas las personas: cada una ocupa una conexión a la base. */
    static final int AT_ONCE = 2;
    private static final int MAX_PER_PERSON = 10;
    /** Copias que se cargan al día: cada una puede ocupar 100 MB. Solo cuentan las que salen bien. */
    static final int MAX_RESTORED = 5;
    /** Archivos que se reciben a la vez: ocupan disco antes de tener turno para cargarse. */
    private static final int RECEIVING = 4;
    private static final String BUSY = "Hay varias copias en curso. Prueba en unos segundos";
    /** Una línea puede llevar una foto: no conviene adelantar lectura. */
    private static final int LINES_AHEAD = 2;

    private final Turns turns = new Turns(AT_ONCE, 1, BUSY);
    private final Turns receiving = new Turns(RECEIVING, 1, BUSY);
    private final RequestLimiter requests;
    private final RequestLimiter restored;
    private final VerifiedEmail verified;
    private final BackupStore store;
    private final BackupFiles files;
    private final WorkspaceRestoration spaces;
    private final TransactionRunner tx;
    private final ChangeLog changes;
    private final Clock clock;

    BackupService(BackupStore store, BackupFiles files, WorkspaceRestoration spaces, TransactionRunner tx, ChangeLog changes, Clock clock,
                  UsageStore usage, VerifiedEmail verified) {
        this.requests = new RequestLimiter(clock, MAX_PER_PERSON, Duration.ofMinutes(10));
        this.restored = RequestLimiter.remembered(usage, "copias-cargadas", clock, MAX_RESTORED, Duration.ofDays(1));
        this.verified = verified;
        this.store = store;
        this.files = files;
        this.spaces = spaces;
        this.tx = tx;
        this.changes = changes;
        this.clock = clock;
    }

    @Override
    public Mono<BackupFile> download(WorkspaceAccess access) {
        return Mono.defer(() -> {
            RoleGuard.require(access, WorkspaceRole.OWNER);
            return verified.toDownload(access.userId()).then(Mono.defer(() -> write(access)));
        }).doOnSuccess(file -> log.info("Copia descargada user={} workspace={} bytes={}", access.userId().value(),
                access.workspaceId().value(), file.size()));
    }

    private Mono<BackupFile> write(WorkspaceAccess access) {
        limit(access.userId());
        Instant now = clock.instant();
        return turns.with(access.userId().value().toString(), tx.inTransaction(store.freeze()
                    .then(Mono.defer(() -> store.describe(access.workspaceId())))
                    .flatMap(space -> files.write(lines(access.workspaceId(), space, now))
                            .map(file -> new BackupFile(fileName(space, now), file.size(), file.content())))));
    }

    private Flux<String> lines(WorkspaceId workspaceId, Map<String, Object> space, Instant now) {
        AtomicLong rows = new AtomicLong();
        Map<String, Object> header = new LinkedHashMap<>();
        header.put("format", Backup.FORMAT);
        header.put("version", Backup.VERSION);
        header.put("createdAt", now.toString());
        header.putAll(space);
        return Flux.concat(Mono.fromSupplier(() -> files.line(header)),
                Flux.fromArray(BackupTable.values()).concatMap(table -> store.rows(workspaceId, table)
                        .map(row -> "{\"table\":\"" + table.table() + "\",\"row\":" + row + "}"), 1)
                        .doOnNext(row -> rows.incrementAndGet()),
                // Sin esta línea se sabe que el archivo está cortado
                Mono.fromSupplier(() -> files.line(Map.of("end", rows.get()))));
    }

    private static String fileName(Map<String, Object> space, Instant now) {
        Map<?, ?> settings = (Map<?, ?>) space.get("workspace");
        String name = Normalizer.normalize((String) settings.get("name"), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return "copia" + (name.isEmpty() ? "" : "-" + name) + "-"
                + LocalDate.ofInstant(now, ZoneId.of((String) settings.get("timezone"))) + ".finanzas";
    }

    @Override
    public Mono<RestoredSpace> restore(UserId userId, Mono<RestoreCommand> received) {
        String person = userId.value().toString();
        return verified.toUpload(userId).then(Mono.defer(() -> {
            limit(userId);
            restored.exhausted(person).ifPresent(wait -> {
                throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                        "Ya cargaste " + MAX_RESTORED + " copias en un día. Prueba mañana", Math.max(1, wait.toSeconds()));
            });
            return receiving.with(person, received.flatMap(command -> restore(userId, command)));
        })).doOnSuccess(done -> restored.use(person));
    }

    private Mono<RestoredSpace> restore(UserId userId, RestoreCommand command) {
        return Mono.defer(() -> {
            WorkspaceId replaced = command.replaced() == null ? null : new WorkspaceId(command.replaced());
            Mono<Void> allowed = replaced == null ? Mono.empty() : spaces.confirmReplacement(userId, replaced, command.password());
            return allowed.then(Mono.defer(() -> turns.with(userId.value().toString(), tx.inTransaction(load(userId, command)
                    .flatMap(done -> replaced == null ? Mono.just(done) : spaces.retire(userId, replaced).thenReturn(done))))));
        }).doOnSuccess(done -> log.info("Copia cargada user={} workspace={} sustituye={}", userId.value(), done.id(), command.replaced()));
    }

    private Mono<RestoredSpace> load(UserId userId, RestoreCommand command) {
        return command.lines().publishOn(LOADING, LINES_AHEAD)
                .switchOnFirst((first, all) -> {
                    if (!first.hasValue()) {
                        return first.isOnError() ? Flux.error(first.getThrowable()) : Flux.error(Backup.invalid("el archivo está vacío"));
                    }
                    Map<?, ?> settings = settings(files.read(first.get()));
                    return spaces.create(userId, settings, command.name(), command.replaced() != null).flatMapMany(space -> {
                        BackupLoad load = new BackupLoad(space.access(), store, files, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC));
                        return all.skip(1).concatMap(load::add, 1).then(Mono.defer(load::finish))
                                .then(Mono.defer(() -> changes.record(space.access().workspaceId(), userId, "workspace",
                                        space.access().workspaceId().value(), "RESTORE", Map.of("name", Map.of("after", space.name())))))
                                .thenReturn(new RestoredSpace(space.access().workspaceId().value(), space.name()));
                    });
                }).single();
    }

    private static Map<?, ?> settings(Map<String, Object> header) {
        if (!Backup.FORMAT.equals(header.get("format")) || !(header.get("version") instanceof Integer version)
                || !(header.get("workspace") instanceof Map<?, ?> settings)) {
            throw Backup.invalid("no es una copia de esta aplicación");
        }
        if (version > Backup.VERSION) {
            throw Backup.invalid("se hizo con una versión más nueva");
        }
        return settings;
    }

    private void limit(UserId userId) {
        requests.use(userId.value().toString()).ifPresent(wait -> {
            throw new TooManyRequestsException("AUTH_TOO_MANY_ATTEMPTS",
                    "Demasiadas copias seguidas. Espera un momento antes de volver a intentar", Math.max(1, wait.toSeconds()));
        });
    }
}
