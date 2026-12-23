package com.finanzas.shared.web;

import java.util.function.Supplier;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/** Lectura de un archivo subido, con tope de tamaño. */
public final class Uploads {

    private Uploads() {
    }

    /** El contenido entero; si pasa de {@code maxBytes}, falla con {@code tooLarge}. Vacío si no se envió el archivo. */
    public static Mono<byte[]> read(Mono<FilePart> file, int maxBytes, Supplier<? extends RuntimeException> tooLarge) {
        return file.flatMap(part -> DataBufferUtils.join(part.content(), maxBytes)).map(buffer -> {
            byte[] bytes = new byte[buffer.readableByteCount()];
            buffer.read(bytes);
            DataBufferUtils.release(buffer);
            return bytes;
        }).onErrorMap(Uploads::exceedsLimit, error -> tooLarge.get());
    }

    /** El límite lo puede cortar el lector del formulario ({@code spring.webflux.multipart}) o la lectura del archivo. */
    private static boolean exceedsLimit(Throwable error) {
        return error instanceof DataBufferLimitException
                || error instanceof ResponseStatusException status && status.getStatusCode().value() == 413
                || error.getCause() != null && exceedsLimit(error.getCause());
    }
}
