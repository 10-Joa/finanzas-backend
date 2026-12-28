package com.finanzas.identity.application.service;

import com.finanzas.identity.application.port.out.SendEmailPort.EmailMessage;
import com.finanzas.shared.domain.Language;

/**
 * La forma de los correos. Los nombres los escribe cualquiera: en el HTML van siempre escapados y en el asunto sin saltos de
 * línea. Estilos en línea y sin imágenes, porque muchos programas de correo ignoran lo demás.
 */
final class EmailLayout {

    private EmailLayout() {
    }

    static EmailMessage build(Language language, String to, String subject, String greeting, String body, String action, String link, String note) {
        String text = greeting + "\n\n" + body + "\n\n" + link + "\n\n" + note + "\n\n" + language.pick("Finanzas Personales", "Finanzas") + "\n";
        String html = HTML.formatted(language.pick("es", "en"), language.pick("Finanzas Personales", "Finanzas"), escape(greeting), escape(body), escape(link), escape(action),
                language.pick("Si el botón no funciona, copia este enlace en tu navegador:", "If the button doesn’t work, copy this link into your browser:"),
                escape(link), escape(note));
        return new EmailMessage(to, subject.replaceAll("\\p{Cntrl}+", " ").strip(), text, html);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static final String HTML = """
            <!DOCTYPE html>
            <html lang="%s">
            <head><meta charset="UTF-8"><meta name="viewport" content="width=device-width, initial-scale=1"></head>
            <body style="margin:0;padding:24px 12px;background:#F6F7F5;font-family:Arial,Helvetica,sans-serif;color:#14201C">
            <div style="max-width:520px;margin:0 auto;padding:28px;background:#FFFFFF;border:1px solid #E3E7E4;border-radius:12px;font-size:16px;line-height:1.5">
            <p style="margin:0 0 20px;font-size:18px;font-weight:bold;color:#0B5F49">%s</p>
            <p style="margin:0 0 12px">%s</p>
            <p style="margin:0 0 24px">%s</p>
            <p style="margin:0 0 24px"><a href="%s" style="display:inline-block;padding:12px 22px;background:#0F7B5F;color:#FFFFFF;text-decoration:none;border-radius:8px;font-weight:bold">%s</a></p>
            <p style="margin:0 0 20px;font-size:13px;color:#5B6560">%s<br><span style="word-break:break-all">%s</span></p>
            <p style="margin:0;font-size:13px;color:#5B6560">%s</p>
            </div>
            </body>
            </html>
            """;
}
