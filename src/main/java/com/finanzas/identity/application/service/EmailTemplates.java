package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.identity.domain.Role;
import java.time.Duration;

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
