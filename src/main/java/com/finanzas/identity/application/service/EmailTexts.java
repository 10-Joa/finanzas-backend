package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.application.port.out.UserRepository;
import com.finanzas.identity.domain.EmailAddress;
import com.finanzas.identity.domain.Role;
import com.finanzas.identity.domain.User;
import com.finanzas.shared.domain.Language;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import reactor.core.publisher.Mono;

/** Los correos que envía la app, en el idioma de quien los recibe. */
interface EmailTexts {

    static EmailTexts in(Language language) {
        return language.pick(new SpanishEmails(), new EnglishEmails());
    }

    /** Para una dirección que puede no tener cuenta: entonces, en el idioma de quien escribe. */
    static Mono<EmailTexts> forAddress(UserRepository users, EmailAddress address, User sender) {
        return users.findByEmail(address).defaultIfEmpty(sender).map(user -> in(user.language()));
    }

    /** Por qué quien iba a quedarse con un espacio ya no puede. */
    enum HeirLoss {
        LEFT, DECLINED, ALSO_LEAVING
    }

    /** Sin el nombre de la cuenta, por lo mismo que {@link #verification}. */
    EmailMessage passwordReset(String to, String link, Duration validFor);

    /** Sin el nombre de la cuenta: quien se registra con un correo ajeno podría usarlo para escribirle a su dueño. */
    EmailMessage verification(String to, String link, Duration validFor);

    EmailMessage invitation(String to, String inviter, String workspace, Role role, String link);

    /**
     * {@code day}: cuándo serían suyos, si quien invita está eliminando su cuenta; si no, al aceptar. {@code already}: los que
     * también recibirá ese día y donde ya es miembro, para no escribirle dos veces.
     */
    EmailMessage ownerInvitation(String to, String owner, List<String> spaces, List<String> already, LocalDate day, String link);

    EmailMessage ownerFound(String to, String heir, List<String> spaces, LocalDate day, String link);

    EmailMessage accountDeletion(String to, LocalDate day, String link);

    EmailMessage accountDeletionReminder(String to, LocalDate day, String link);

    EmailMessage newOwner(String to, String owner, List<String> spaces, LocalDate day, String link);

    EmailMessage released(String to, String owner, boolean recovered, List<String> spaces, String link);

    /** {@code why}: por qué ya no puede quedarse con ellos. */
    EmailMessage heirLeft(String to, String heir, HeirLoss why, List<String> spaces, LocalDate day, boolean postponed, String link);
}
