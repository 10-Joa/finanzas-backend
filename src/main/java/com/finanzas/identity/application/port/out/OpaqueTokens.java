package com.finanzas.identity.application.port.out;

/** Tokens opacos aleatorios (refresh, recuperación, invitación). En la base solo se guarda su hash. */
public interface OpaqueTokens {

    /** Token nuevo, aleatorio y de al menos 256 bits. */
    String generate();

    /** Hash determinista para buscarlo en la base. */
    String hash(String token);
}
