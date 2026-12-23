package com.finanzas.savings.adapter.in.web;

import com.finanzas.identity.api.WorkspaceAccess;
import com.finanzas.savings.adapter.in.web.dto.GoalProgressResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalProjectionResponse;
import com.finanzas.savings.adapter.in.web.dto.GoalResponse;
import com.finanzas.savings.adapter.in.web.dto.TermOptionsResponse;
import com.finanzas.savings.application.port.in.GoalCoverUseCase;
import com.finanzas.savings.application.port.in.GoalForecastQuery;
import com.finanzas.savings.domain.CoverAsset;
import com.finanzas.shared.web.CurrentWorkspace;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

/** Adaptador de entrada HTTP: avance, simulador, opciones por plazo y foto de una meta. */
@RestController
@RequestMapping("/api/v1/savings/goals/{goalId}")
class GoalForecastController {

    private final GoalForecastQuery forecast;
    private final GoalCoverUseCase cover;

    GoalForecastController(GoalForecastQuery forecast, GoalCoverUseCase cover) {
        this.forecast = forecast;
        this.cover = cover;
    }

    @GetMapping("/progress")
    Mono<GoalProgressResponse> progress(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return forecast.progress(access, goalId).map(GoalProgressResponse::of);
    }

    @GetMapping("/projection")
    Mono<GoalProjectionResponse> projection(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                            @RequestParam BigDecimal monthly) {
        return forecast.simulate(access, goalId, monthly).map(GoalProjectionResponse::of);
    }

    @GetMapping("/term-options")
    Mono<TermOptionsResponse> termOptions(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                          @RequestParam(required = false) BigDecimal years) {
        return forecast.terms(access, goalId, years).map(TermOptionsResponse::of);
    }

    @PostMapping("/cover")
    Mono<GoalResponse> uploadCover(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId,
                                   @RequestPart(name = "file", required = false) Mono<FilePart> file) {
        return cover.upload(access, goalId, file.flatMap(GoalForecastController::bytes)
                .onErrorMap(GoalForecastController::exceedsLimit, error -> CoverAsset.tooLarge())).map(GoalResponse::of);
    }

    /** Con {@code ETag}: si la foto no cambió, el navegador recibe un 304 y usa su copia. */
    @GetMapping("/cover")
    Mono<ResponseEntity<byte[]>> cover(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return cover.download(access, goalId).map(file -> ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.mime()))
                .cacheControl(CacheControl.noCache().cachePrivate())
                .eTag(file.id().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.content()));
    }

    @DeleteMapping("/cover")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> removeCover(@CurrentWorkspace WorkspaceAccess access, @PathVariable UUID goalId) {
        return cover.remove(access, goalId);
    }

    private static Mono<byte[]> bytes(FilePart part) {
        return DataBufferUtils.join(part.content(), CoverAsset.MAX_BYTES).map(buffer -> {
            byte[] bytes = new byte[buffer.readableByteCount()];
            buffer.read(bytes);
            DataBufferUtils.release(buffer);
            return bytes;
        });
    }

    /** El límite lo puede cortar el lector del formulario ({@code spring.webflux.multipart}) o la lectura del archivo. */
    private static boolean exceedsLimit(Throwable error) {
        return error instanceof DataBufferLimitException
                || error instanceof ResponseStatusException status && status.getStatusCode().value() == 413
                || error.getCause() != null && exceedsLimit(error.getCause());
    }
}
