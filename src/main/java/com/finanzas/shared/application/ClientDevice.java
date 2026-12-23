package com.finanzas.shared.application;

import java.util.Optional;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

/** El navegador o la app de la petición en curso, para mostrarlo en la lista de sesiones. Lo deja {@code RequestIdFilter}. */
public final class ClientDevice {

    private static final int MAX_LENGTH = 200;

    private ClientDevice() {
    }

    public static Context write(Context context, String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return context;
        }
        String clean = userAgent.replaceAll("\\p{Cntrl}", "").strip();
        return context.put(ClientDevice.class, clean.length() > MAX_LENGTH ? clean.substring(0, MAX_LENGTH) : clean);
    }

    /** El dispositivo, o vacío si la petición no lo dijo. */
    public static Mono<Optional<String>> current() {
        return Mono.deferContextual(context -> Mono.just(context.<String>getOrEmpty(ClientDevice.class)));
    }
}
