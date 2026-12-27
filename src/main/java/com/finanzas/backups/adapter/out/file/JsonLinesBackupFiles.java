package com.finanzas.backups.adapter.out.file;

import com.finanzas.backups.application.port.out.BackupFiles;
import com.finanzas.backups.domain.Backup;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@Component
class JsonLinesBackupFiles implements BackupFiles {

    private static final int BLOCK = 64 * 1024;

    private final DefaultDataBufferFactory buffers = DefaultDataBufferFactory.sharedInstance;
    private final JsonMapper json;
    private final ObjectReader reader;

    JsonLinesBackupFiles(JsonMapper json) {
        this.json = json;
        this.reader = json.readerFor(new TypeReference<Map<String, Object>>() { })
                .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    public String line(Map<String, ?> values) {
        return json.writeValueAsString(values);
    }

    @Override
    public Map<String, Object> read(String line) {
        try {
            Map<String, Object> values = reader.readValue(line);
            if (values != null) {
                return values;
            }
        } catch (JacksonException e) {
            // Sigue abajo: el detalle del lector llevaría datos del archivo
        }
        throw Backup.invalid("no es una copia de esta aplicación");
    }

    @Override
    public Mono<Written> write(Flux<String> lines) {
        return Mono.fromCallable(() -> Files.createTempFile("copia-", ".finanzas")).subscribeOn(Schedulers.boundedElastic())
                .flatMap(path -> DataBufferUtils.write(blocks(lines), path)
                        .then(Mono.fromCallable(() -> Files.size(path)).subscribeOn(Schedulers.boundedElastic()))
                        .map(size -> new Written(size, DataBufferUtils.read(path, buffers, BLOCK).doFinally(signal -> delete(path))))
                        .doOnError(error -> delete(path))
                        .doOnCancel(() -> delete(path)));
    }

    /** Une las líneas cortas: escribirlas una a una sería lento. */
    private Flux<DataBuffer> blocks(Flux<String> lines) {
        return Flux.defer(() -> {
            long[] sizes = new long[2];   // bytes del bloque y del archivo
            return lines.map(line -> (line + "\n").getBytes(StandardCharsets.UTF_8))
                    .doOnNext(bytes -> {
                        sizes[1] += bytes.length;
                        if (sizes[1] > Backup.MAX_BYTES) {
                            throw Backup.tooLarge();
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
                    .map(block -> buffers.join(block.stream().map(buffers::wrap).toList()));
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
