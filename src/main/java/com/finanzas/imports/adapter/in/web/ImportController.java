package com.finanzas.imports.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.imports.adapter.in.web.dto.ImportBatchResponse;
import com.finanzas.imports.adapter.in.web.dto.ImportPreviewResponse;
import com.finanzas.imports.application.port.in.ImportsUseCase;
import com.finanzas.imports.application.port.in.UploadedFile;
import com.finanzas.imports.domain.SourceTable;
import com.finanzas.shared.application.RequestLanguage;
import com.finanzas.shared.web.CurrentWorkspace;
import com.finanzas.shared.web.Uploads;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP de importaciones. El espacio sale de {@code @CurrentWorkspace}; el rol lo exige el caso de uso. */
@RestController
@RequestMapping("/api/v1/imports")
class ImportController {

    private final ImportsUseCase imports;

    ImportController(ImportsUseCase imports) {
        this.imports = imports;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Mono<ImportBatchResponse> upload(@CurrentWorkspace WorkspaceAccess access,
                                     @RequestPart(name = "file", required = false) Mono<FilePart> file) {
        Mono<UploadedFile> uploaded = Uploads.received(file, SourceTable::tooLarge)
                .map(part -> new UploadedFile(part.filename(), Uploads.read(Mono.just(part), SourceTable.MAX_BYTES, SourceTable::tooLarge)));
        return imports.upload(access, uploaded).map(ImportBatchResponse::of);
    }

    @GetMapping("/{batchId}")
    Mono<ImportPreviewResponse> preview(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID batchId) {
        return imports.preview(access, batchId).zipWith(RequestLanguage.current(), ImportPreviewResponse::of);
    }

    @PostMapping("/{batchId}/confirm")
    Mono<ImportBatchResponse> confirm(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID batchId) {
        return imports.confirm(access, batchId).map(ImportBatchResponse::of);
    }

    @DeleteMapping("/{batchId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> undo(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID batchId) {
        return imports.undo(access, batchId);
    }
}
