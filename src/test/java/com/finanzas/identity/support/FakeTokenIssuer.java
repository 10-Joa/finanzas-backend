package com.finanzas.identity.support;

import com.finanzas.identity.application.port.out.TokenIssuer;
import com.finanzas.identity.domain.User;

public class FakeTokenIssuer implements TokenIssuer {

    @Override
    public AccessToken issue(User user) {
        return new AccessToken("jwt-" + user.id().value(), 900);
    }
}
