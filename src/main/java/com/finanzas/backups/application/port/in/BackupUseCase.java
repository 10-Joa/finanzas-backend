package com.finanzas.backups.application.port.in;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.domain.UserId;
import java.util.UUID;
import org.springframework.core.io.buffer.DataBuffer;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Descargar un espacio entero en un archivo y volver a cargarlo como un espacio nuevo. */
public interface BackupUseCase {

    /** Solo el dueño. */
    Mono<BackupFile> download(WorkspaceAccess access);

    /** {@code command} recibe el archivo: no se pide hasta saber que esta persona puede cargar otra copia ahora. */
    Mono<RestoredSpace> restore(UserId userId, Mono<RestoreCommand> command);

    record BackupFile(String name, long size, Flux<DataBuffer> content) {
    }

    /**
     * {@code lines}: el archivo, línea a línea. {@code name}: null conserva el de la copia. {@code replaced}: el espacio
     * propio al que sustituye, que pide {@code password}; null si no sustituye a ninguno.
     */
    record RestoreCommand(Flux<String> lines, String name, UUID replaced, String password) {
    }

    record RestoredSpace(UUID id, String name) {
    }
}
