package com.finanzas.identity.adapter.in.job;

import com.finanzas.identity.application.port.in.DeleteWorkspaceUseCase;
import com.finanzas.identity.application.port.in.EraseDueAccountsUseCase;
import com.finanzas.shared.application.RequestIdContext;
import java.time.Duration;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/** Tarea programada: elimina las cuentas y los espacios cuyo plazo ya pasó, y antes avisa a quien le queda poco. */
@Component
@ConditionalOnProperty(name = "app.account-deletion.job-enabled", matchIfMissing = true)
class AccountErasureJob {

    private static final Logger log = LoggerFactory.getLogger(AccountErasureJob.class);
    private static final Duration MAX_DURATION = Duration.ofMinutes(10);

    private final EraseDueAccountsUseCase accounts;
    private final DeleteWorkspaceUseCase workspaces;

    AccountErasureJob(EraseDueAccountsUseCase accounts, DeleteWorkspaceUseCase workspaces) {
        this.accounts = accounts;
        this.workspaces = workspaces;
    }

    @Scheduled(fixedDelayString = "${app.account-deletion.job-interval}", initialDelayString = "10s")
    void run() {
        String requestId = UUID.randomUUID().toString();
        try {
            Long erased = accounts.remindDue().thenMany(Flux.concat(accounts.eraseDue(), workspaces.eraseDue())).reduce(Long::sum)
                    .contextWrite(ctx -> ctx.put(RequestIdContext.KEY, requestId)).block(MAX_DURATION);
            if (erased != null && erased > 0) {
                log.info("Cuentas y espacios eliminados={} ejecución={}", erased, requestId);
            }
        } catch (RuntimeException e) {
            log.error("Falló la eliminación de cuentas y espacios ejecución={}", requestId, e);
        }
    }
}
