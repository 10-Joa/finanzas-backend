package com.finanzas.identity.application.service;

import com.finanzas.identity.application.IdentityProperties;
import com.finanzas.identity.application.port.in.AuthSession;
import com.finanzas.identity.application.port.in.RegisterUserUseCase;
import com.finanzas.identity.application.port.out.MembershipRepository;
import com.finanzas.identity.application.port.out.PasswordHasher;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.application.port.out.WorkspaceRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Membership;
import com.finanzas.identity.domain.PasswordPolicy;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.identity.domain.Workspace;
import com.finanzas.shared.application.DomainEventPublisher;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.application.TransactionRunner;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.Language;
import com.finanzas.shared.domain.Masks;
import com.finanzas.shared.domain.ValidationException;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Currency;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
class RegisterUserService implements RegisterUserUseCase {

    private static final Logger log = LoggerFactory.getLogger(RegisterUserService.class);

    private final UserRepository users;
    private final WorkspaceRepository workspaces;
    private final MembershipRepository memberships;
    private final PasswordHasher hasher;
    private final SessionIssuer sessions;
    private final TransactionRunner tx;
    private final IdentityProperties properties;
    private final DomainEventPublisher events;
    private final Clock clock;
    private final EmailVerificationSender verification;

    RegisterUserService(UserRepository users, WorkspaceRepository workspaces, MembershipRepository memberships,
                        PasswordHasher hasher, SessionIssuer sessions, TransactionRunner tx, IdentityProperties properties,
                        DomainEventPublisher events, Clock clock, EmailVerificationSender verification) {
        this.users = users;
        this.workspaces = workspaces;
        this.memberships = memberships;
        this.hasher = hasher;
        this.sessions = sessions;
        this.tx = tx;
        this.properties = properties;
        this.events = events;
        this.clock = clock;
        this.verification = verification;
    }

    @Override
    public Mono<AuthSession> register(RegisterUserCommand command) {
        return Mono.defer(() -> {
            EmailAddress email = new EmailAddress(command.email());
            PasswordPolicy.validate(command.password(), "password");
            Currency currency = parseCurrency(command.baseCurrency());
            ZoneId zone = parseZone(command.timezone());
            return users.existsByEmail(email).flatMap(exists -> {
                if (exists) {
                    return Mono.<AuthSession>error(emailTaken());
                }
                return hasher.hash(command.password())
                        .zipWith(RequestLanguage.current())
                        .flatMap(ready -> tx.inTransaction(create(command, email, ready.getT1(), ready.getT2(), currency, zone)))
                        // El evento sale después de confirmar la transacción: quien lo escucha ya encuentra el espacio en la base.
                        .doOnNext(created -> {
                            if (created.workspace() != null) {
                                WorkspaceEvents.created(events, clock, created.workspace(), created.user().id());
                            }
                        })
                        .flatMap(created -> created.user().isEmailVerified() ? Mono.just(created) : verification.sendInBackground(created.user()).thenReturn(created))
                        .map(Created::session);
            });
        });
    }

    /** Lo que deja el registro: la sesión para responder y el espacio (null si no se pidió) y el usuario para publicar el evento. */
    private record Created(AuthSession session, Workspace workspace, User user) {
    }

    private Mono<Created> create(RegisterUserCommand command, EmailAddress email, String hash, Language language, Currency currency, ZoneId zone) {
        User registered = User.register(email, hash, command.name()).withLanguage(language);
        User user = properties.emailVerification() ? registered : registered.withEmailVerified(clock.instant());
        Workspace workspace = command.createWorkspace() ? Workspace.createPersonal(language.pick("Mis finanzas", "My finances"), currency, zone) : null;
        Mono<Void> ownSpace = workspace == null ? Mono.empty() : workspaces.save(workspace)
                .then(memberships.save(new Membership(user.id(), workspace.id(), Role.OWNER))).then();
        return users.save(user)
                .then(ownSpace)
                .then(sessions.open(user))
                .map(session -> new Created(session, workspace, user))
                .doOnSuccess(created -> log.info("Usuario registrado user={} workspace={} correo={}",
                        user.id().value(), workspace == null ? "ninguno" : workspace.id().value(), Masks.email(email.value())))
                .onErrorMap(DuplicateKeyException.class, e -> emailTaken());
    }

    private Currency parseCurrency(String code) {
        String value = (code == null || code.isBlank()) ? properties.defaultBaseCurrency() : code.strip().toUpperCase();
        try {
            return Currency.getInstance(value);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("baseCurrency", "La moneda no es válida (use un código ISO 4217 como PEN o USD)");
        }
    }

    private ZoneId parseZone(String timezone) {
        String value = (timezone == null || timezone.isBlank()) ? properties.defaultTimezone() : timezone.strip();
        try {
            return ZoneId.of(value);
        } catch (DateTimeException e) {
            throw new ValidationException("timezone", "La zona horaria no es válida (por ejemplo America/Lima)");
        }
    }

    private static ConflictException emailTaken() {
        return new ConflictException("AUTH_EMAIL_TAKEN", "Ya existe una cuenta con ese correo");
    }
}
