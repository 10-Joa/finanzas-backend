package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.TokenIssuer;
import com.finanzas.identity.domain.User;
import java.util.UUID;

/** Emite "jwt-<id de sesión>" para poder leer la sesión del token en las pruebas. */
public class FakeTokenIssuer implements TokenIssuer {

    public static UUID sessionOf(String accessToken) {
        return UUID.fromString(accessToken.substring("jwt-".length()));
    }

    @Override
    public AccessToken issue(User user, UUID sessionId) {
        return new AccessToken("jwt-" + sessionId, 900);
    }
}
