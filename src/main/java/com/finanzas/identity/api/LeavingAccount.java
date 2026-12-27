package com.finanzas.identity.api;

import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;

/** Quien pidió eliminar su cuenta entra solo para recuperarla, elegir quién se queda con sus espacios o descargar lo suyo. */
public final class LeavingAccount {

    /** Lo añade el servidor al leer el token: no lo trae quien llama. */
    public static final String CLAIM = "leaving";

    /** Lo único que puede pedir. Lo demás responde 403 {@code ACCOUNT_LEAVING}. */
    public static final ServerWebExchangeMatcher ALLOWED = ServerWebExchangeMatchers.matchers(
            ServerWebExchangeMatchers.pathMatchers(HttpMethod.GET, "/api/v1/me", "/api/v1/workspaces",
                    "/api/v1/workspaces/{workspaceId}/members", "/api/v1/reports/export.csv", "/api/v1/backups"),
            ServerWebExchangeMatchers.pathMatchers(HttpMethod.POST, "/api/v1/me/deletion", "/api/v1/auth/logout"),
            ServerWebExchangeMatchers.pathMatchers(HttpMethod.DELETE, "/api/v1/me/deletion"));

    private LeavingAccount() {
    }

    public static boolean is(Authentication authentication) {
        return authentication != null && authentication.getPrincipal() instanceof Jwt jwt && jwt.hasClaim(CLAIM);
    }
}
