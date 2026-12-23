package com.finanzas.shared.domain;

/** Enmascara datos personales para los logs (nunca registrar correos completos). */
public final class Masks {

    private Masks() {
    }

    /** Enmascara todos los correos que aparezcan dentro de un texto. */
    public static String emailsIn(String text) {
        return text == null ? "-" : text.replaceAll("([^\\s@<>\"'(\\[:;,=])[^\\s@<>\"'(\\[:;,=]*@", "$1***@");
    }

    /** ana@correo.com -> a***@correo.com */
    public static String email(String email) {
        if (email == null || email.isBlank()) {
            return "-";
        }
        int at = email.indexOf('@');
        if (at <= 0) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
