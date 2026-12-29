package com.finanzas.identity.application.service;

import com.finanzas.identity.api.AccountErasureParticipant;
import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.DeleteAccountUseCase;
import com.finanzas.identity.application.port.in.EraseDueAccountsUseCase;
import com.finanzas.identity.application.port.in.UserView;
import com.finanzas.identity.application.port.out.AccountDeletionRepository;
import com.finanzas.identity.application.port.out.InvitationRepository;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.RefreshTokenRepository;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository.UserWorkspace;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Invitation;
import com.finanzas.identity.domain.Member;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.SpaceDecision;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.application.Turns;
import com.finanzas.shared.domain.BusinessRuleException;
import com.finanzas.shared.domain.NotFoundException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.domain.WorkspaceId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.util.function.Tuples;

/**
 * Eliminar la cuenta no borra nada hasta que pasa el plazo: cierra sus sesiones y, mientras tanto, solo puede volver a entrar
 * para recuperarla. Para los demás miembros todo sigue igual.
 * Un espacio solo pasa a quien ella eligió: si esa persona ya no está o también se va, se borra. Si no llegó a decidir, pasa a otro miembro.
 */
@Service
class DeleteAccountService implements DeleteAccountUseCase, EraseDueAccountsUseCase {

    private static final Logger log = LoggerFactory.getLogger(DeleteAccountService.class);
    private static final Duration REMIND_BEFORE = Duration.ofDays(3);

    /** Con invitaciones, el correo sale dentro de la transacción: si el servidor de correo va lento, no se acaban las conexiones. */
    private final Turns inviting = new Turns(2, 1, "Hay varias invitaciones enviándose. Prueba en unos segundos");
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final WorkspaceRepository workspaces;
    private final AccountDeletionRepository deletions;
    private final WorkspaceAccessService access;
    private final InvitationRepository invitations;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordConfirmation passwords;
    private final SpaceHandover handover;
    private final TransactionRunner tx;
    private final List<AccountErasureParticipant> participants;
    private final HeirInvitations heirs;
    private final LostHeirs lostHeirs;
    private final DeletionNotices notices;
    private final IdentityProperties properties;
    private final Clock clock;

    DeleteAccountService(UserRepository users, MembershipRepository memberships, WorkspaceRepository workspaces,
                         AccountDeletionRepository deletions, WorkspaceAccessService access, InvitationRepository invitations, RefreshTokenRepository refreshTokens,
                         PasswordConfirmation passwords, SpaceHandover handover, TransactionRunner tx, List<AccountErasureParticipant> participants,
                         HeirInvitations heirs, LostHeirs lostHeirs, DeletionNotices notices, IdentityProperties properties, Clock clock) {
        this.users = users;
        this.memberships = memberships;
        this.workspaces = workspaces;
        this.deletions = deletions;
        this.access = access;
        this.invitations = invitations;
        this.refreshTokens = refreshTokens;
        this.passwords = passwords;
        this.handover = handover;
        this.tx = tx;
        this.participants = participants;
        this.heirs = heirs;
        this.lostHeirs = lostHeirs;
        this.notices = notices;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Mono<UserView> request(UserId userId, String password, List<SpaceChoice> spaces) {
        boolean invites = spaces != null && spaces.stream().anyMatch(choice -> "INVITE".equals(choice.action()));
        return invites ? inviting.with(userId.value().toString(), schedule(userId, password, spaces)) : schedule(userId, password, spaces);
    }

    private Mono<UserView> schedule(UserId userId, String password, List<SpaceChoice> spaces) {
        return passwords.confirm(userId, password).flatMap(user -> {
            // Si ya la había pedido solo cambia lo que elige: la fecha es la misma
            Instant at = user.deletionAt() == null ? clock.instant().plus(properties.deletionGrace()) : user.deletionAt();
            // Antes de anular las invitaciones: después ya no se sabría quién esperaba
            Map<WorkspaceId, EmailAddress> before = new LinkedHashMap<>();
            Map<WorkspaceId, EmailAddress> after = new LinkedHashMap<>();
            return tx.inTransaction(users.findByIdForUpdate(userId)
                            .then(Mono.defer(() -> heirsOf(userId).doOnNext(before::putAll)))
                            .thenMany(owned(userId))
                            // Antes de mirar quién hay: después de esto no entra nadie más
                            .concatMap(space -> invitations.revokeAll(space.workspace().id(), clock.instant()))
                            .then(Mono.defer(() -> decide(user, spaces == null ? List.of() : spaces)))
                            // Al final, con todo lo demás en regla: un correo no se puede deshacer
                            .flatMap(decisions -> invite(user, spaces, decisions, at).thenReturn(decisions))
                            .flatMap(decisions -> deletions.decisions(userId).collectList()
                                    .flatMap(earlier -> deletions.schedule(userId, at, decisions)
                                            // A quien ya se le avisó no se le escribe otra vez
                                            .then(Mono.defer(() -> user.deletionAt() == null
                                                    ? refreshTokens.revokeAllForUser(userId, clock.instant()) : Mono.empty()))
                                            .thenReturn(decisions.stream().filter(decision -> !earlier.contains(decision)).toList())))
                            .flatMap(chosen -> heirsOf(userId).doOnNext(after::putAll).thenReturn(chosen)))
                    .flatMap(chosen -> notices.chosen(user, at, notInvited(chosen, after)))
                    .then(Mono.defer(() -> notices.released(user, false, released(before, after))))
                    .then(Mono.defer(() -> user.deletionAt() == null ? firstTime(user, at) : Mono.empty()))
                    .thenReturn(UserView.from(user.withDeletion(at)))
                    .doOnSuccess(done -> log.info("Eliminación de cuenta programada user={} fecha={}", userId.value(), at));
        });
    }

    /** También se entera quien le iba a pasar un espacio, o lo invitó a quedárselo: tiene que elegir a otra persona. */
    private Mono<Void> firstTime(User user, Instant at) {
        return notices.requested(user, at)
                .then(Mono.defer(() -> tx.inTransaction(lostHeirs.giveTime(Flux.concat(deletions.promisedTo(user.id()),
                        // Sin confirmar, el correo invitado puede ser de otra persona
                        user.isEmailVerified() ? deletions.promisedTo(user.email()) : Flux.empty())))))
                .flatMap(spaces -> notices.heirLeft(user.id(), EmailTexts.HeirLoss.ALSO_LEAVING, spaces));
    }

    /** Una decisión válida por espacio, y ninguno con más miembros sin decidir. */
    private Mono<List<SpaceDecision>> decide(User user, List<SpaceChoice> choices) {
        UserId userId = user.id();
        return Flux.fromIterable(choices).concatMap(choice -> decision(user, choice)).collectList().flatMap(decisions -> {
            Map<WorkspaceId, SpaceDecision> bySpace = new LinkedHashMap<>();
            for (SpaceDecision decision : decisions) {
                if (bySpace.put(decision.workspaceId(), decision) != null) {
                    return Mono.error(new ValidationException("spaces", "Hay un espacio repetido"));
                }
            }
            return owned(userId).filter(space -> !bySpace.containsKey(space.workspace().id()))
                    .filterWhen(space -> others(space.workspace().id(), userId).hasElements())
                    .concatMap(space -> space.workspace().isBeingDeleted()
                            ? Mono.just(new SpaceDecision(space.workspace().id(), null))   // ya lo había decidido
                            : Mono.<SpaceDecision>error(new BusinessRuleException("SPACE_DECISION_REQUIRED",
                                    "Elige qué hacer con «" + space.workspace().name() + "»: tiene más miembros")))
                    .collectList()
                    .map(decided -> Stream.concat(decisions.stream(), decided.stream()).toList());
        });
    }

    private Mono<Void> invite(User user, List<SpaceChoice> choices, List<SpaceDecision> decisions, Instant until) {
        Map<EmailAddress, List<SpaceDecision>> byPerson = new LinkedHashMap<>();
        decisions.stream().filter(decision -> decision.invitationId() != null).forEach(decision -> choices.stream()
                .filter(choice -> choice.workspaceId().equals(decision.workspaceId().value()))
                .forEach(choice -> byPerson.computeIfAbsent(new EmailAddress(choice.email()), email -> new ArrayList<>()).add(decision)));
        return Flux.fromIterable(byPerson.entrySet()).concatMap(person -> namesFor(person.getKey(), decisions)
                .flatMap(already -> heirs.invite(user, person.getKey(), person.getValue(), already, until))).then();
    }

    /** Las decisiones cuya persona no recibió ya una invitación, que se lo cuenta todo. */
    private static List<SpaceDecision> notInvited(List<SpaceDecision> chosen, Map<WorkspaceId, EmailAddress> heirs) {
        Set<EmailAddress> invited = chosen.stream().filter(decision -> decision.invitationId() != null)
                .map(decision -> heirs.get(decision.workspaceId())).collect(Collectors.toSet());
        return chosen.stream().filter(decision -> !invited.contains(heirs.get(decision.workspaceId()))).toList();
    }

    /** Los que se le pasan a esa misma persona donde ya es miembro: van en el mismo correo que su invitación. */
    private Mono<List<String>> namesFor(EmailAddress address, List<SpaceDecision> decisions) {
        return Flux.fromIterable(decisions).filter(decision -> decision.newOwner() != null)
                .filterWhen(decision -> heirOf(decision).map(address::equals).defaultIfEmpty(false))
                .concatMap(decision -> workspaces.findById(decision.workspaceId())).map(Workspace::name).collectList();
    }

    private Mono<SpaceDecision> decision(User user, SpaceChoice choice) {
        UserId userId = user.id();
        if (choice.workspaceId() == null) {
            return Mono.error(new ValidationException("spaces", "Falta el espacio"));
        }
        WorkspaceId workspaceId = new WorkspaceId(choice.workspaceId());
        return access.require(userId, workspaceId, Role.OWNER).then(workspaces.findById(workspaceId)).flatMap(space -> {
            if (space.isBeingDeleted()) {
                return Mono.error(new ValidationException("spaces", "«" + space.name() + "» ya se va a borrar. Consérvalo para elegir otra cosa"));
            }
            if ("DELETE".equals(choice.action()) && choice.newOwnerId() == null) {
                return Mono.just(new SpaceDecision(workspaceId, null));
            }
            if ("INVITE".equals(choice.action()) && choice.newOwnerId() == null) {
                return heirs.check(user, workspaceId, new EmailAddress(choice.email())).thenReturn(new SpaceDecision(workspaceId, null, UUID.randomUUID()));
            }
            if (!"TRANSFER".equals(choice.action()) || choice.newOwnerId() == null || choice.newOwnerId().equals(userId.value())) {
                return Mono.error(new ValidationException("spaces", "Elige TRANSFER con otro miembro, INVITE con un correo, o DELETE"));
            }
            UserId newOwner = new UserId(choice.newOwnerId());
            return memberships.findMember(workspaceId, newOwner)
                    .switchIfEmpty(Mono.error(() -> new NotFoundException("MEMBER_NOT_FOUND", "Esa persona no es miembro del espacio")))
                    .flatMap(SpaceHandover::staying)
                    .thenReturn(new SpaceDecision(workspaceId, newOwner));
        });
    }

    @Override
    public Mono<UserView> cancel(UserId userId) {
        return tx.inTransaction(users.findByIdForUpdate(userId)
                        .switchIfEmpty(Mono.error(() -> new NotFoundException("El usuario")))
                        .flatMap(user -> heirsOf(userId).flatMap(before -> deletions.cancel(userId).thenReturn(Tuples.of(user, before)))))
                .flatMap(done -> notices.released(done.getT1(), true, released(done.getT2(), Map.of()))
                        .thenReturn(UserView.from(done.getT1().withDeletion(null))))
                .doOnSuccess(done -> log.info("Eliminación de cuenta cancelada user={}", userId.value()));
    }

    /** Quién cuenta ahora con cada espacio: el miembro elegido, o a quien se invitó y aún no responde. */
    private Mono<Map<WorkspaceId, EmailAddress>> heirsOf(UserId userId) {
        return deletions.decisions(userId).collectList().flatMapIterable(all -> all)
                .concatMap(decision -> heirOf(decision).map(address -> Map.entry(decision.workspaceId(), address)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue, LinkedHashMap::new);
    }

    private Mono<EmailAddress> heirOf(SpaceDecision decision) {
        if (decision.invitationId() != null) {
            return invitations.findById(decision.workspaceId(), decision.invitationId())
                    .filter(invitation -> invitation.isPending(clock.instant())).map(Invitation::email);
        }
        // Quien ya salió del espacio dejó de esperarlo; y sin confirmar, el correo puede ser de otra persona
        return decision.newOwner() == null ? Mono.empty() : memberships.find(decision.newOwner(), decision.workspaceId())
                .flatMap(member -> users.findById(decision.newOwner())).filter(User::isEmailVerified).map(User::email);
    }

    /** Lo que cada persona esperaba y ya no recibirá. */
    private static Map<EmailAddress, List<WorkspaceId>> released(Map<WorkspaceId, EmailAddress> before, Map<WorkspaceId, EmailAddress> after) {
        return before.entrySet().stream().filter(heir -> !heir.getValue().equals(after.get(heir.getKey())))
                .collect(Collectors.groupingBy(Map.Entry::getValue, LinkedHashMap::new, Collectors.mapping(Map.Entry::getKey, Collectors.toList())));
    }

    /** El servidor pudo estar apagado los últimos días: nadie pierde su cuenta sin el aviso prometido. */
    private Mono<Void> giveTime() {
        return deletions.giveTimeToRemind(clock.instant(), clock.instant().plus(REMIND_BEFORE))
                .filter(late -> late > 0)
                .doOnNext(late -> log.warn("Eliminaciones aplazadas por no haberse podido recordar a tiempo: {}", late))
                .then();
    }

    /** Con un plazo más corto que el aviso, basta con el correo de cuando la pidió. */
    @Override
    public Mono<Long> remindDue() {
        return Flux.defer(() -> properties.deletionGrace().compareTo(REMIND_BEFORE) <= 0 ? Flux.<UserId>empty()
                        : giveTime().thenMany(Flux.defer(() -> deletions.findToRemind(clock.instant(), clock.instant().plus(REMIND_BEFORE)))))
                .concatMap(users::findById)
                .filter(user -> user.deletionAt() != null)
                .concatMap(user -> notices.remind(user).filter(sent -> sent)
                        .flatMap(sent -> deletions.markReminded(user.id(), clock.instant()).thenReturn(sent))
                        .onErrorResume(error -> {
                            log.error("No se pudo recordar la eliminación user={}", user.id().value(), error);
                            return Mono.empty();
                        }))
                .count();
    }

    @Override
    public Mono<Long> eraseDue() {
        return Flux.defer(() -> deletions.findDue(clock.instant()))
                .concatMap(userId -> tx.inTransaction(erase(userId))
                        .doOnNext(erased -> log.info("Cuenta eliminada user={}", userId.value()))
                        .onErrorResume(error -> {
                            log.error("No se pudo eliminar la cuenta user={}", userId.value(), error);
                            return Mono.empty();
                        }))
                .count();
    }

    /** Vuelve a leer a la persona ya reservada: pudo arrepentirse en el último momento. */
    private Mono<User> erase(UserId userId) {
        Instant now = clock.instant();
        return users.findByIdForUpdate(userId).filter(user -> user.isDeletionDue(now)).flatMap(user -> {
            User erased = user.erased(now);
            return deletions.decisions(userId).collect(Collectors.toMap(SpaceDecision::workspaceId, Function.identity()))
                    .flatMapMany(decisions -> workspaces.findByMember(userId).collectList().flatMapIterable(all -> all)
                            .concatMap(space -> leave(userId, erased.name(), space, decisions.get(space.workspace().id()))))
                    .then(Mono.defer(() -> deletions.erase(user, erased, now)))
                    .thenMany(Flux.fromIterable(participants).concatMap(p -> p.onAccountErased(userId, erased.name())))
                    .then(Mono.just(erased));
        });
    }

    private Mono<Void> leave(UserId userId, String newName, UserWorkspace space, SpaceDecision decision) {
        WorkspaceId id = space.workspace().id();
        if (space.role() != Role.OWNER) {
            return SpaceHandover.changed(memberships.remove(id, userId)).then(Mono.defer(() -> handover.left(id, userId, newName, space.role())));
        }
        if (space.workspace().isBeingDeleted() || (decision != null && decision.deletes())) {
            return deletions.deleteWorkspace(id);
        }
        return others(id, userId).collectList().flatMap(members -> {
            Optional<Member> heir = decision == null
                    // Se lo pasaron en el mismo instante en que pedía la baja y no se le preguntó: antes que borrar lo de otros, a un editor
                    ? members.stream().min(Comparator.comparing((Member m) -> m.role() != Role.EDITOR))
                    : members.stream().filter(m -> m.userId().equals(decision.newOwner()) && !m.leaving()).findFirst();
            // Está solo, o la persona elegida se fue, o se está yendo, y no quiso dárselo a nadie más
            return heir.map(member -> handover.handOver(id, userId, newName, member)).orElseGet(() -> deletions.deleteWorkspace(id));
        });
    }

    private Flux<UserWorkspace> owned(UserId userId) {
        return workspaces.findByMember(userId).filter(space -> space.role() == Role.OWNER);
    }

    private Flux<Member> others(WorkspaceId workspaceId, UserId userId) {
        return memberships.listMembers(workspaceId).filter(member -> !member.userId().equals(userId));
    }
}
