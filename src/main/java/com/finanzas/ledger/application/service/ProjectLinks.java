package com.finanzas.ledger.application.service;

import com.finanzas.ledger.api.ProjectLinkValidator;
import com.finanzas.ledger.domain.Transaction;
import java.util.List;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Comprueba el proyecto y el trabajo de un movimiento antes de guardarlo. */
@Component
class ProjectLinks {

    private final List<ProjectLinkValidator> validators;

    ProjectLinks(List<ProjectLinkValidator> validators) {
        this.validators = validators;
    }

    Mono<Void> check(Transaction t) {
        return t.projectId() == null ? Mono.empty() : Flux.fromIterable(validators)
                .concatMap(v -> v.check(t.workspaceId(), t.projectId(), t.projectItemId()))
                .then();
    }
}
