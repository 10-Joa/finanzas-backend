package com.finanzas.backups.application.port.out;

import java.util.Map;
import org.springframework.core.io.buffer.DataBuffer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** El archivo de la copia. */
public interface BackupFiles {

    String line(Map<String, ?> values);

    /** Falla con {@code BACKUP_INVALID} si no es un objeto JSON. */
    Map<String, Object> read(String line);

    /** Lo escribe entero antes de enviarlo: una descarga lenta no retiene la base, y un fallo a medias no da una copia cortada. */
    Mono<Written> write(Flux<String> lines);

    /** El archivo se borra al terminar de leer {@code content}. */
    record Written(long size, Flux<DataBuffer> content) {
    }
}
