package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.out.SendEmailPort;
import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.application.service.EmailTexts.HeirLoss;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.PromisedSpace;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.UsageStore;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Correos de quien elimina su cuenta y de quien se queda con sus espacios. Salen después de guardar y en segundo plano: si uno
 * falla, lo pedido sigue en pie. Sin confirmar, el correo puede ser de otra persona y no se le escribe.
 */
@Component
class DeletionNotices {


    private static final String RECOVER = "/recover-account";
    private static final Logger log = LoggerFactory.getLogger(DeletionNotices.class);

    private final UserRepository users;
    private final WorkspaceRepository workspaces;
    private final SendEmailPort email;
    private final EmailQuota quota;
    private final IdentityProperties properties;
    private final SendingLimits limits;

    DeletionNotices(UserRepository users, WorkspaceRepository workspaces, SendEmailPort email, EmailQuota quota, IdentityProperties properties,
                    Clock clock, UsageStore usage) {
        this.limits = new SendingLimits(clock, usage, "avisos");
        this.users = users;
        this.workspaces = workspaces;
        this.email = email;
        this.quota = quota;
        this.properties = properties;
    }

    /** Si alguien más lo pidió desde su sesión, el correo la avisa a tiempo. */
    Mono<Void> requested(User user, Instant at) {
        return inBackground(send(user.id(), user, true, (texts, to) -> texts.accountDeletion(to, day(at), page(RECOVER))).then());
    }

    /** Unos días antes de borrarla. Responde {@code false} si no salió y conviene volver a intentarlo. */
    Mono<Boolean> remind(User user) {
        return user.isEmailVerified()
                ? send(user.id(), user, true, (texts, to) -> texts.accountDeletionReminder(to, day(user.deletionAt()), page(RECOVER)))
                : Mono.just(true);
    }

    /** Un correo por persona, con todos los suyos. A quien además se invita a otro ya se lo dice la invitación. */
    Mono<Void> chosen(User owner, Instant at, List<SpaceDecision> decisions) {
        Map<UserId, List<WorkspaceId>> byHeir = decisions.stream().filter(decision -> !decision.deletes()).collect(Collectors.groupingBy(
                SpaceDecision::newOwner, LinkedHashMap::new, Collectors.mapping(SpaceDecision::workspaceId, Collectors.toList())));
        return inBackground(Flux.fromIterable(byHeir.entrySet())
                .concatMap(heir -> Mono.zip(users.findById(heir.getKey()), names(heir.getValue()))
                        .flatMap(found -> send(owner.id(), found.getT1(), false, (texts, to) -> texts.newOwner(to, owner.name(), found.getT2(), day(at), page("/settings")))))
                .then());
    }

    private Mono<List<String>> names(List<WorkspaceId> spaces) {
        return Flux.fromIterable(spaces).concatMap(workspaces::findById).map(Workspace::name).collectList().filter(names -> !names.isEmpty());
    }

    /** Contaban con un espacio y ya no será suyo: {@code recovered}, porque su dueño se queda; si no, porque eligió otra cosa. */
    Mono<Void> released(User owner, boolean recovered, Map<EmailAddress, List<WorkspaceId>> spaces) {
        return inBackground(Flux.fromIterable(spaces.entrySet())
                .concatMap(heir -> names(heir.getValue())
                        .filter(names -> limits.allow(owner.id().value().toString(), heir.getKey()) && quota.tryUse())
                        .zipWith(EmailTexts.forAddress(users, heir.getKey(), owner))
                        .flatMap(found -> email.send(found.getT2().released(heir.getKey().value(), owner.name(), recovered, found.getT1(), page("/"))))
                        .then()
                        .onErrorResume(error -> {
                            log.error("No se pudo avisar a quien ya no recibirá un espacio user={}", owner.id().value(), error);
                            return Mono.empty();
                        }))
                .then());
    }

    /** Quien iba a recibirlos ya no puede: cada dueño aún está a tiempo de elegir a otra persona. */
    Mono<Void> heirLeft(UserId heir, HeirLoss why, List<PromisedSpace> spaces) {
        return inBackground(users.findById(heir).flatMap(gone -> lost(heir.value().toString(), gone.name(), why, spaces)));
    }

    /** No hace falta que tenga cuenta: se le nombra por el correo que escribió el dueño. */
    Mono<Void> declined(EmailAddress invited, List<PromisedSpace> spaces) {
        return inBackground(lost(invited.value(), invited.value(), HeirLoss.DECLINED, spaces));
    }

    /** Un correo por dueño: sus espacios comparten la fecha. */
    private Mono<Void> lost(String cause, String name, HeirLoss why, List<PromisedSpace> spaces) {
        Map<UserId, List<PromisedSpace>> byOwner = spaces.stream().collect(Collectors.groupingBy(PromisedSpace::owner, LinkedHashMap::new, Collectors.toList()));
        return Flux.fromIterable(byOwner.values())
                .concatMap(lost -> users.findById(lost.getFirst().owner()).flatMap(owner -> send(cause, owner, true, (texts, to) -> texts.heirLeft(to, name, why,
                        lost.stream().map(PromisedSpace::name).toList(), day(lost.getFirst().at()), lost.getFirst().postponed(), page(RECOVER)))))
                .then();
    }

    /** {@code owner}: con la fecha en que se va, si está eliminando su cuenta; si no, el espacio ya no es suyo. */
    Mono<Void> ownerFound(User owner, String heir, List<String> spaces) {
        return inBackground(send(owner.id(), owner, false, (texts, to) -> texts.ownerFound(to, heir, spaces,
                owner.deletionAt() == null ? null : day(owner.deletionAt()), page("/"))).then());
    }

    private Mono<Boolean> send(UserId cause, User user, boolean important, BiFunction<EmailTexts, String, EmailMessage> message) {
        return send(cause.value().toString(), user, important, message);
    }

    /** {@code cause}: quién lo provoca. {@code important}: sin este aviso alguien podría perder sus datos. */
    private Mono<Boolean> send(String cause, User user, boolean important, BiFunction<EmailTexts, String, EmailMessage> message) {
        return Mono.defer(() -> {
            if (!user.isEmailVerified() || !user.isEnabled()) {
                return Mono.just(false);
            }
            if (!limits.allow(cause, user.email()) || !(important ? quota.tryUseReserved() : quota.tryUse())) {
                log.warn("Aviso de eliminación omitido: demasiados envíos user={}", user.id().value());
                return Mono.just(false);
            }
            return email.send(message.apply(EmailTexts.in(user.language()), user.email().value())).thenReturn(true);
        }).onErrorResume(error -> {
            log.error("No se pudo avisar por correo de una eliminación user={}", user.id().value(), error);
            return Mono.just(false);
        });
    }

    private static Mono<Void> inBackground(Mono<Void> notices) {
        return Mono.deferContextual(context -> {
            notices.onErrorResume(error -> {
                log.error("No se pudieron preparar los avisos de una eliminación", error);
                return Mono.empty();
            }).contextWrite(context).subscribe();
            return Mono.empty();
        });
    }

    private LocalDate day(Instant at) {
        return at.atZone(ZoneId.of(properties.defaultTimezone())).toLocalDate();
    }

    private String page(String path) {
        return properties.frontendUrl() + path;
    }
}
