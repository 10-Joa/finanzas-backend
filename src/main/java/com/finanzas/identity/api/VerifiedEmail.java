package com.finanzas.identity.api;

import com.finanzas.shared.domain.UserId;
import reactor.core.publisher.Mono;

/**
 * Los archivos exigen el correo confirmado: es lo que más ocupa y más trabajo da al servidor, y una cuenta con un correo
 * inventado no debe poder llenarlo. Falla con {@code EMAIL_NOT_VERIFIED}. Lo demás se usa sin confirmar.
 */
public interface VerifiedEmail {

    /** Fotos, importaciones y copias que se cargan. */
    Mono<Void> toUpload(UserId user);

    /** Reportes y copias. Quien ya pidió eliminar su cuenta siempre puede llevarse sus datos. */
    Mono<Void> toDownload(UserId user);
}
