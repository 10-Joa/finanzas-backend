package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.OpaqueTokens;

/** Tokens predecibles (tok-1, tok-2...) con hash "H(token)". */
public class SequentialOpaqueTokens implements OpaqueTokens {

    private int counter;

    @Override
    public String generate() {
        counter++;
        return "tok-" + counter;
    }

    @Override
    public String hash(String token) {
        return "H(" + token + ")";
    }
}
