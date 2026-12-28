package com.finanzas.shared.web;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.springframework.core.ResolvableType;
import org.springframework.core.codec.StringDecoder;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.Part;
import org.springframework.util.MultiValueMap;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Lectura de un archivo subido, con tope de tamaño. */
public final class Uploads {

    /** Con una conexión lenta de verdad caben 100 MB; quien envía a cuentagotas no ocupa un sitio para siempre. */
    private static final Duration MAX_RECEIVING = Duration.ofMinutes(10);

    private Uploads() {
    }

    /** El archivo ya recibido (en disco si es grande), sin cargarlo en memoria; si es demasiado grande, falla con {@code tooLarge}. */
    public static Mono<FilePart> received(Mono<FilePart> file, Supplier<? extends RuntimeException> tooLarge) {
        return inTime(file).onErrorMap(Uploads::exceedsLimit, error -> tooLarge.get());
    }

    private static <T> Mono<T> inTime(Mono<T> received) {
        return received.timeout(MAX_RECEIVING).onErrorMap(TimeoutException.class,
                error -> new ResponseStatusException(HttpStatus.REQUEST_TIMEOUT, "El archivo tardó demasiado en llegar. Prueba con una conexión mejor"));
    }

    /** El contenido entero; si pasa de {@code maxBytes}, falla con {@code tooLarge}. Vacío si no se envió el archivo. */
    public static Mono<byte[]> read(Mono<FilePart> file, int maxBytes, Supplier<? extends RuntimeException> tooLarge) {
        return inTime(file).flatMap(part -> DataBufferUtils.join(part.content(), maxBytes)).map(buffer -> {
            byte[] bytes = new byte[buffer.readableByteCount()];
            buffer.read(bytes);
            DataBufferUtils.release(buffer);
            return bytes;
        }).onErrorMap(Uploads::exceedsLimit, error -> tooLarge.get());
    }

    /** El formulario entero, para cuando el archivo llega con otros campos. */
    public static Mono<MultiValueMap<String, Part>> form(ServerWebExchange exchange, Supplier<? extends RuntimeException> tooLarge) {
        return inTime(exchange.getMultipartData()).onErrorMap(Uploads::exceedsLimit, error -> tooLarge.get());
    }

    /** El archivo línea a línea, sin tenerlo entero en memoria; si una pasa de {@code maxLineBytes}, falla con {@code tooLong}. */
    public static Flux<String> lines(FilePart file, int maxLineBytes, Supplier<? extends RuntimeException> tooLong) {
        StringDecoder decoder = StringDecoder.textPlainOnly(List.of("\n"), true);
        decoder.setMaxInMemorySize(maxLineBytes);
        return decoder.decode(file.content(), ResolvableType.forClass(String.class), MediaType.TEXT_PLAIN, Map.of())
                .onErrorMap(Uploads::exceedsLimit, error -> tooLong.get());
    }

    /** El límite lo puede cortar el lector del formulario ({@code spring.webflux.multipart}) o la lectura del archivo. */
    private static boolean exceedsLimit(Throwable error) {
        return error instanceof DataBufferLimitException
                || error instanceof ResponseStatusException status && status.getStatusCode().value() == 413
                || error.getCause() != null && exceedsLimit(error.getCause());
    }
}
