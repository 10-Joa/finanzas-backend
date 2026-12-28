package com.finanzas.backups.adapter.in.web;

import com.finanzas.backups.adapter.in.web.dto.RestoredWorkspaceResponse;
import com.finanzas.backups.application.port.in.BackupUseCase;
import com.finanzas.backups.application.port.in.BackupUseCase.RestoreCommand;
import com.finanzas.backups.domain.Backup;
import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.ValidationException;
import com.finanzas.shared.web.CurrentWorkspace;
import com.finanzas.shared.web.Uploads;
import java.util.UUID;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.FormFieldPart;
import org.springframework.http.codec.multipart.Part;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP del tag Backups. Cargar no lleva {@code X-Workspace-Id}: quien lo hace puede no tener espacios. */
@RestController
@RequestMapping("/api/v1/backups")
class BackupController {

    private final BackupUseCase backups;

    BackupController(BackupUseCase backups) {
        this.backups = backups;
    }

    @GetMapping
    Mono<ResponseEntity<Flux<DataBuffer>>> download(@CurrentWorkspace WorkspaceAccess access) {
        return backups.download(access).map(file -> ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.name() + "\"")
                .body(file.content()));
    }

    @PostMapping("/restore")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<RestoredWorkspaceResponse> restore(@AuthenticationPrincipal Jwt jwt, ServerWebExchange exchange) {
        Mono<RestoreCommand> command = Uploads.form(exchange, Backup::tooLarge).map(form -> {
            if (!(form.getFirst("file") instanceof FilePart file)) {
                throw new ValidationException("file", "Falta el archivo");
            }
            return new RestoreCommand(
                    Uploads.lines(file, Backup.MAX_LINE_BYTES, () -> Backup.invalid("no es una copia de esta aplicación")),
                    field(form, "name"), replaced(field(form, "replaceWorkspaceId")), field(form, "password"));
        });
        return backups.restore(UserId.of(jwt.getSubject()), command).map(RestoredWorkspaceResponse::of);
    }

    private static String field(MultiValueMap<String, Part> form, String name) {
        return form.getFirst(name) instanceof FormFieldPart field && !field.value().isBlank() ? field.value() : null;
    }

    private static UUID replaced(String id) {
        try {
            return id == null ? null : UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw new ValidationException("replaceWorkspaceId", "El espacio no es válido");
        }
    }
}
