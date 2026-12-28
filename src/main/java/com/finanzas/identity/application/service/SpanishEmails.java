package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import com.finanzas.shared.domain.Language;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Los correos en español. */
final class SpanishEmails implements EmailTexts {

    @Override
    public EmailMessage passwordReset(String to, String link, Duration validFor) {
        return EmailLayout.build(Language.SPANISH, to, "Recupera tu contraseña", "Hola:",
                "Recibimos una solicitud para cambiar tu contraseña. Elige una nueva con este enlace. Vale "
                        + text(validFor) + " y se usa una sola vez.",
                "Cambiar mi contraseña", link, "Si no fuiste tú, ignora este mensaje: tu contraseña no cambia.");
    }

    @Override
    public EmailMessage verification(String to, String link, Duration validFor) {
        return EmailLayout.build(Language.SPANISH, to, "Confirma tu correo", "Hola:",
                "Alguien creó una cuenta en Finanzas Personales con este correo. Si fuiste tú, confírmalo con este enlace. Vale "
                        + text(validFor) + ".",
                "Confirmar mi correo", link, "Si no fuiste tú, ignora este mensaje y no pulses el botón.");
    }

    @Override
    public EmailMessage invitation(String to, String inviter, String workspace, Role role, String link) {
        String label = role == Role.EDITOR ? "Editor (puede registrar y editar)" : "Visualizador (solo consulta)";
        return EmailLayout.build(Language.SPANISH, to, inviter + " te invitó a «" + workspace + "»", "Hola:",
                inviter + " te invitó al espacio «" + workspace + "» de Finanzas Personales como " + label
                        + ". Acepta o rechaza la invitación con este enlace. Vale 7 días y se usa una sola vez.",
                "Ver la invitación", link, "Si no esperabas esta invitación, ignora este mensaje: no pasa nada.");
    }

    @Override
    public EmailMessage ownerInvitation(String to, String owner, List<String> spaces, List<String> already, LocalDate day, String link) {
        String names = join(spaces);
        String them = (spaces.size() > 1 ? "los espacios " : "el espacio ") + names;
        String what = day == null
                ? owner + " quiere pasarte " + them + " de Finanzas Personales. Si aceptas, serás su dueño en ese momento, con todo "
                        + "lo que contiene. Acepta o rechaza con este enlace. Vale 7 días y se usa una sola vez."
                : owner + " va a eliminar su cuenta de Finanzas Personales y quiere que te quedes con " + them + ". Si aceptas, entrarás como Editor y "
                        + (spaces.size() > 1 ? "serán tuyos el " : "será tuyo el ") + text(day)
                        + ", salvo que cambie de idea. Acepta o rechaza con este enlace antes de ese día. Se usa una sola vez."
                        + (already.isEmpty() ? "" : " Además, ese mismo día " + (already.size() > 1 ? "serán tuyos " : "será tuyo ") + join(already)
                                + ", donde ya estás: para eso no tienes que hacer nada.");
        return EmailLayout.build(Language.SPANISH, to, owner + " quiere pasarte " + join(Stream.concat(spaces.stream(), already.stream()).toList()), "Hola:", what,
                "Ver la invitación", link, "Si no esperabas esta invitación, ignora este mensaje: no pasa nada.");
    }

    @Override
    public EmailMessage ownerFound(String to, String heir, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        return EmailLayout.build(Language.SPANISH, to, heir + " aceptó quedarse con " + names, "Hola:",
                heir + " aceptó tu invitación. " + (day == null
                        ? names + " ya es suyo y saliste del espacio. No se borró nada."
                        : names + (spaces.size() > 1 ? " serán suyos el " : " será suyo el ") + text(day) + ", cuando se elimine tu cuenta."),
                "Abrir Finanzas", link, "No tienes que hacer nada más.");
    }

    /** «A», «B» y «C». */
    private static String join(List<String> spaces) {
        List<String> names = spaces.stream().map(name -> "«" + name + "»").toList();
        int last = names.size() - 1;
        return last == 0 ? names.getFirst() : String.join(", ", names.subList(0, last)) + " y " + names.get(last);
    }

    @Override
    public EmailMessage accountDeletion(String to, LocalDate day, String link) {
        String date = text(day);
        return EmailLayout.build(Language.SPANISH, to, "Tu cuenta se eliminará el " + date, "Hola:",
                "Pediste eliminar tu cuenta de Finanzas Personales. Se borrará el " + date + ". Cerramos tu sesión en todos tus "
                        + "dispositivos. Si cambias de idea, entra antes de ese día con tu correo y tu contraseña y recupérala: todo estará como lo dejaste.",
                "Recuperar mi cuenta", link, "Si no fuiste tú, recupera tu cuenta y cambia tu contraseña.");
    }

    @Override
    public EmailMessage accountDeletionReminder(String to, LocalDate day, String link) {
        String date = text(day);
        return EmailLayout.build(Language.SPANISH, to, "Queda poco: tu cuenta se eliminará el " + date, "Hola:",
                "Te recordamos que tu cuenta de Finanzas Personales se borrará el " + date + ", con todo lo que contiene. Después no podremos "
                        + "recuperarla. Si quieres conservarla, entra antes de ese día con tu correo y tu contraseña.",
                "Recuperar mi cuenta", link, "Si ya no la quieres, no tienes que hacer nada.");
    }

    @Override
    public EmailMessage newOwner(String to, String owner, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return EmailLayout.build(Language.SPANISH, to, owner + " te pasará " + names, "Hola:",
                owner + " va a eliminar su cuenta de Finanzas Personales y te eligió para que te quedes con " + (many ? "los espacios " : "el espacio ") + names
                        + (many ? ". Serán tuyos el " : ". Será tuyo el ") + text(day) + ", salvo que cambie de idea. No tienes que hacer nada.",
                many ? "Ver los espacios" : "Ver el espacio", link,
                many ? "Si no quieres alguno, sal de él antes de ese día, desde Ajustes." : "Si no lo quieres, sal del espacio antes de ese día, desde Ajustes.");
    }

    @Override
    public EmailMessage released(String to, String owner, boolean recovered, List<String> spaces, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return EmailLayout.build(Language.SPANISH, to, names + (many ? " ya no pasarán a ti" : " ya no pasará a ti"), "Hola:",
                (recovered ? owner + " recuperó su cuenta de Finanzas Personales y se queda con " + names
                        : owner + " cambió lo que eligió para " + names)
                        + (many ? ". Ya no serán tuyos en la fecha que te dijimos." : ". Ya no será tuyo en la fecha que te dijimos."),
                "Abrir Finanzas", link,
                "No tienes que hacer nada. Si ya estabas en el espacio, sigues con el mismo rol. Si tenías una invitación sin responder, ya no sirve.");
    }

    @Override
    public EmailMessage heirLeft(String to, String heir, HeirLoss why, List<String> spaces, LocalDate day, boolean postponed, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return EmailLayout.build(Language.SPANISH, to, "Elige a otra persona para " + names, "Hola:",
                "Al eliminar tu cuenta elegiste a " + heir + " para que se quedara con " + (many ? "los espacios " : "el espacio ") + names + ", pero " + reason(why)
                        + ". Si no eliges a otra persona, " + (many ? "se borrarán" : "el espacio se borrará") + " para todos el " + text(day) + ".",
                "Elegir a otra persona", link, postponed
                        ? "Faltaba poco, así que movimos a ese día la eliminación de tu cuenta para darte tiempo a elegir."
                        : "La fecha en que se elimina tu cuenta no cambia.");
    }

    private static String reason(HeirLoss why) {
        return switch (why) {
            case LEFT -> "salió del espacio";
            case DECLINED -> "rechazó la invitación";
            case ALSO_LEAVING -> "también va a eliminar su cuenta";
        };
    }

    private static String text(LocalDate day) {
        return day.format(DateTimeFormatter.ofPattern("d 'de' MMMM 'de' uuuu", Locale.forLanguageTag("es")));
    }

    private static String text(Duration validFor) {
        long minutes = validFor.toMinutes();
        if (minutes % 60 != 0) {
            return minutes == 1 ? "1 minuto" : minutes + " minutos";
        }
        return minutes == 60 ? "1 hora" : minutes / 60 + " horas";
    }
}
