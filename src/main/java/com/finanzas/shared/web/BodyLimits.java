package com.finanzas.shared.web;

import org.springframework.boot.webflux.autoconfigure.WebHttpHandlerBuilderCustomizer;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.adapter.WebHttpHandlerBuilder;
import reactor.core.publisher.Flux;

/**
 * Cuánto puede ocupar el cuerpo de una petición según su ruta. Corta antes de escribir en disco si la cabecera ya anuncia de
 * más, y al recibir si no lo anuncia. Va delante de todo y no como filtro: el formulario se lee de la petición original.
 */
@Component
class BodyLimits implements WebHttpHandlerBuilderCustomizer {

    private static final long MB = 1024 * 1024;
    /** El archivo más grande de cada una y un margen para los demás campos. */
    private static final long BACKUP = 101 * MB;
    private static final long IMPORT = 11 * MB;
    private static final long PHOTO = 6 * MB;
    private static final long OTHER = MB;

    @Override
    public void customize(WebHttpHandlerBuilder builder) {
        builder.httpHandlerDecorator(next -> (request, response) -> next.handle(limited(request), response));
    }

    static ServerHttpRequest limited(ServerHttpRequest request) {
        long max = limitFor(RequestPaths.decoded(request));
        return new ServerHttpRequestDecorator(request) {
            @Override
            public Flux<DataBuffer> getBody() {
                return Flux.defer(() -> getHeaders().getContentLength() > max ? Flux.error(tooLarge(max)) : counted(super.getBody(), max));
            }
        };
    }

    private static long limitFor(String path) {
        if (path.equals("/api/v1/backups/restore")) {
            return BACKUP;
        }
        if (path.equals("/api/v1/imports")) {
            return IMPORT;
        }
        return path.startsWith("/api/v1/savings/goals/") && path.endsWith("/cover") ? PHOTO : OTHER;
    }

    private static Flux<DataBuffer> counted(Flux<DataBuffer> body, long max) {
        long[] read = {0};
        return body.handle((buffer, sink) -> {
            read[0] += buffer.readableByteCount();
            if (read[0] > max) {
                DataBufferUtils.release(buffer);
                sink.error(tooLarge(max));
            } else {
                sink.next(buffer);
            }
        });
    }

    private static DataBufferLimitException tooLarge(long max) {
        return new DataBufferLimitException("body>" + max);
    }
}
