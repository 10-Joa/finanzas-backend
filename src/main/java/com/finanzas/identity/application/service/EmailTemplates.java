package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * Textos de los correos. Los nombres los escribe cualquiera: en el HTML van siempre escapados y en el asunto sin saltos de
 * línea. Estilos en línea y sin imágenes, porque muchos programas de correo ignoran lo demás.
 */
final class EmailTemplates {

    private EmailTemplates() {
    }

    /** Sin el nombre de la cuenta, por lo mismo que {@link #verification}. */
    static EmailMessage passwordReset(String to, String link, Duration validFor) {
        return build(to, "Recupera tu contraseña", "Hola:",
                "Recibimos una solicitud para cambiar tu contraseña. Elige una nueva con este enlace. Vale "
                        + text(validFor) + " y se usa una sola vez.",
                "Cambiar mi contraseña", link, "Si no fuiste tú, ignora este mensaje: tu contraseña no cambia.");
    }

    /** Sin el nombre de la cuenta: quien se registra con un correo ajeno podría usarlo para escribirle a su dueño. */
    static EmailMessage verification(String to, String link, Duration validFor) {
        return build(to, "Confirma tu correo", "Hola:",
                "Alguien creó una cuenta en Finanzas Personales con este correo. Si fuiste tú, confírmalo con este enlace. Vale "
                        + text(validFor) + ".",
                "Confirmar mi correo", link, "Si no fuiste tú, ignora este mensaje y no pulses el botón.");
    }

    static EmailMessage invitation(String to, String inviter, String workspace, Role role, String link) {
        String label = role == Role.EDITOR ? "Editor (puede registrar y editar)" : "Visualizador (solo consulta)";
        return build(to, inviter + " te invitó a «" + workspace + "»", "Hola:",
                inviter + " te invitó al espacio «" + workspace + "» de Finanzas Personales como " + label
                        + ". Acepta o rechaza la invitación con este enlace. Vale 7 días y se usa una sola vez.",
                "Ver la invitación", link, "Si no esperabas esta invitación, ignora este mensaje: no pasa nada.");
    }

    /**
     * {@code day}: cuándo serían suyos, si quien invita está eliminando su cuenta; si no, al aceptar. {@code already}: los que
     * también recibirá ese día y donde ya es miembro, para no escribirle dos veces.
     */
    static EmailMessage ownerInvitation(String to, String owner, List<String> spaces, List<String> already, LocalDate day, String link) {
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
        return build(to, owner + " quiere pasarte " + join(Stream.concat(spaces.stream(), already.stream()).toList()), "Hola:", what,
                "Ver la invitación", link, "Si no esperabas esta invitación, ignora este mensaje: no pasa nada.");
    }

    static EmailMessage ownerFound(String to, String heir, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        return build(to, heir + " aceptó quedarse con " + names, "Hola:",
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

    static EmailMessage accountDeletion(String to, LocalDate day, String link) {
        String date = text(day);
        return build(to, "Tu cuenta se eliminará el " + date, "Hola:",
                "Pediste eliminar tu cuenta de Finanzas Personales. Se borrará el " + date + ". Cerramos tu sesión en todos tus "
                        + "dispositivos. Si cambias de idea, entra antes de ese día con tu correo y tu contraseña y recupérala: todo estará como lo dejaste.",
                "Recuperar mi cuenta", link, "Si no fuiste tú, recupera tu cuenta y cambia tu contraseña.");
    }

    static EmailMessage newOwner(String to, String owner, List<String> spaces, LocalDate day, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return build(to, owner + " te pasará " + names, "Hola:",
                owner + " va a eliminar su cuenta de Finanzas Personales y te eligió para que te quedes con " + (many ? "los espacios " : "el espacio ") + names
                        + (many ? ". Serán tuyos el " : ". Será tuyo el ") + text(day) + ", salvo que cambie de idea. No tienes que hacer nada.",
                many ? "Ver los espacios" : "Ver el espacio", link,
                many ? "Si no quieres alguno, sal de él antes de ese día, desde Ajustes." : "Si no lo quieres, sal del espacio antes de ese día, desde Ajustes.");
    }

    static EmailMessage released(String to, String owner, boolean recovered, List<String> spaces, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return build(to, names + (many ? " ya no pasarán a ti" : " ya no pasará a ti"), "Hola:",
                (recovered ? owner + " recuperó su cuenta de Finanzas Personales y se queda con " + names
                        : owner + " cambió lo que eligió para " + names)
                        + (many ? ". Ya no serán tuyos en la fecha que te dijimos." : ". Ya no será tuyo en la fecha que te dijimos."),
                "Abrir Finanzas", link,
                "No tienes que hacer nada. Si ya estabas en el espacio, sigues con el mismo rol. Si tenías una invitación sin responder, ya no sirve.");
    }

    /** {@code why}: «salió del espacio», «rechazó la invitación» o «también va a eliminar su cuenta». */
    static EmailMessage heirLeft(String to, String heir, String why, List<String> spaces, LocalDate day, boolean postponed, String link) {
        String names = join(spaces);
        boolean many = spaces.size() > 1;
        return build(to, "Elige a otra persona para " + names, "Hola:",
                "Al eliminar tu cuenta elegiste a " + heir + " para que se quedara con " + (many ? "los espacios " : "el espacio ") + names + ", pero " + why
                        + ". Si no eliges a otra persona, " + (many ? "se borrarán" : "el espacio se borrará") + " para todos el " + text(day) + ".",
                "Elegir a otra persona", link, postponed
                        ? "Faltaba poco, así que movimos a ese día la eliminación de tu cuenta para darte tiempo a elegir."
                        : "La fecha en que se elimina tu cuenta no cambia.");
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

    private static EmailMessage build(String to, String subject, String greeting, String body, String action, String link, String note) {
        String text = greeting + "\n\n" + body + "\n\n" + link + "\n\n" + note + "\n\nFinanzas Personales\n";
        String html = HTML.formatted(escape(greeting), escape(body), escape(link), escape(action), escape(link), escape(note));
        return new EmailMessage(to, subject.replaceAll("\\p{Cntrl}+", " ").strip(), text, html);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static final String HTML = """
            <!DOCTYPE html>
            <html lang="es">
            <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1"></head>
            <body style="margin:0;padding:24px 12px;background:#F6F7F5;font-family:Arial,Helvetica,sans-serif;color:#14201C">
            <div style="max-width:520px;margin:0 auto;padding:28px;background:#FFFFFF;border:1px solid #E3E7E4;border-radius:12px;font-size:16px;line-height:1.5">
            <p style="margin:0 0 20px;font-size:18px;font-weight:bold;color:#0B5F49">Finanzas Personales</p>
            <p style="margin:0 0 12px">%s</p>
            <p style="margin:0 0 24px">%s</p>
            <p style="margin:0 0 24px"><a href="%s" style="display:inline-block;padding:12px 22px;background:#0F7B5F;color:#FFFFFF;text-decoration:none;border-radius:8px;font-weight:bold">%s</a></p>
            <p style="margin:0 0 20px;font-size:13px;color:#5B6560">Si el botón no funciona, copia este enlace en tu navegador:<br><span style="word-break:break-all">%s</span></p>
            <p style="margin:0;font-size:13px;color:#5B6560">%s</p>
            </div>
            </body>
            </html>
            """;
}
