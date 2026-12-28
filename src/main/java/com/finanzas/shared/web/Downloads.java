package com.finanzas.shared.web;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/**
 * Una descarga larga se escribe entera en disco antes de enviarla: quien la recibe despacio no retiene una conexión a la base,
 * y un fallo a medias no da un archivo cortado.
 */
public final class Downloads {

    private static final int BLOCK = 64 * 1024;
    private static final Duration FORGOTTEN = Duration.ofHours(1);
    private static final DefaultDataBufferFactory BUFFERS = DefaultDataBufferFactory.sharedInstance;

    /** El archivo se borra al terminar de leer {@code content}. */
    public record Written(long size, Flux<DataBuffer> content) {
    }

    private Downloads() {
    }

    /** {@code maxBytes}: si pasa de ahí, falla con {@code tooLarge}. */
    public static Mono<Written> write(Flux<String> pieces, long maxBytes, Supplier<? extends RuntimeException> tooLarge) {
        return Mono.fromCallable(Downloads::newFile).subscribeOn(Schedulers.boundedElastic())
                .flatMap(path -> DataBufferUtils.write(blocks(pieces, maxBytes, tooLarge), path)
                        .then(Mono.fromCallable(() -> Files.size(path)).subscribeOn(Schedulers.boundedElastic()))
                        .map(size -> new Written(size, DataBufferUtils.read(path, BUFFERS, BLOCK).doFinally(signal -> delete(path))))
                        .doOnError(error -> delete(path))
                        .doOnCancel(() -> delete(path)));
    }

    public static Path directory() {
        return Path.of(System.getProperty("java.io.tmpdir"), "finanzas-descargas");
    }

    /** Aprovecha para borrar los que quedaron de alguien que se desconectó justo antes de empezar a recibir. */
    private static Path newFile() throws IOException {
        Path directory = Files.createDirectories(directory());
        Instant limit = Instant.now().minus(FORGOTTEN);
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(file -> isOlder(file, limit)).forEach(Downloads::delete);
        }
        return Files.createTempFile(directory, "descarga-", ".tmp");
    }

    private static boolean isOlder(Path file, Instant limit) {
        try {
            return Files.getLastModifiedTime(file).toInstant().isBefore(limit);
        } catch (IOException e) {
            return false;   // otra descarga lo acaba de borrar
        }
    }

    /** Une los trozos cortos: escribirlos uno a uno sería lento. */
    private static Flux<DataBuffer> blocks(Flux<String> pieces, long maxBytes, Supplier<? extends RuntimeException> tooLarge) {
        return Flux.defer(() -> {
            long[] sizes = new long[2];   // bytes del bloque y del archivo
            return pieces.map(piece -> piece.getBytes(StandardCharsets.UTF_8))
                    .doOnNext(bytes -> {
                        sizes[1] += bytes.length;
                        if (sizes[1] > maxBytes) {
                            throw tooLarge.get();
                        }
                    })
                    .bufferUntil(bytes -> {
                        sizes[0] += bytes.length;
                        if (sizes[0] < BLOCK) {
                            return false;
                        }
                        sizes[0] = 0;
                        return true;
                    })
                    .map(block -> BUFFERS.join(block.stream().map(BUFFERS::wrap).toList()));
        });
    }

    private static void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
