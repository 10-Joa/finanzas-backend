package com.finanzas.recurring.adapter.in.job;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.finanzas.shared.application.RequestIdContext;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class RecurringTransactionsJobTest {

    @Test
    void cada_ejecucion_lleva_su_propio_request_id() {
        List<String> ids = new ArrayList<>();
        RecurringTransactionsJob job = new RecurringTransactionsJob(() -> Mono.deferContextual(ctx -> {
            ids.add(ctx.get(RequestIdContext.KEY));
            return Mono.just(0);
        }));
        job.run();
        job.run();
        assertThat(ids).hasSize(2).doesNotHaveDuplicates();
    }

    @Test
    void un_fallo_no_detiene_las_siguientes_ejecuciones() {
        RecurringTransactionsJob job = new RecurringTransactionsJob(() -> Mono.error(new IllegalStateException("base caída")));
        assertThatCode(job::run).doesNotThrowAnyException();
    }
}
