package com.finanzas.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DataBufferLimitException;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import reactor.core.publisher.Flux;

class BodyLimitsTest {

    private static final int MB = 1024 * 1024;

    private final AtomicLong sent = new AtomicLong();

    /** Envía de MB en MB, con o sin decir cuánto será. */
    private long receive(String path, int megabytes, boolean announced) {
        var body = Flux.range(0, megabytes).map(i -> DefaultDataBufferFactory.sharedInstance.wrap(new byte[MB])).doOnNext(buffer -> sent.addAndGet(MB));
        var request = MockServerHttpRequest.post(path);
        if (announced) {
            request.contentLength((long) megabytes * MB);
        }
        return BodyLimits.limited(request.body(body)).getBody().map(buffer -> (long) buffer.readableByteCount()).reduce(0L, Long::sum).block();
    }

    @Test
    void cada_ruta_admite_lo_que_usa() {
        assertThat(receive("/api/v1/backups/restore", 101, true)).isEqualTo(101L * MB);
        assertThat(receive("/api/v1/imports", 11, false)).isEqualTo(11L * MB);
        assertThat(receive("/api/v1/savings/goals/x/cover", 6, true)).isEqualTo(6L * MB);
        assertThat(receive("/api/v1/transactions", 1, false)).isEqualTo(MB);
    }

    @Test
    void si_anuncia_de_mas_no_se_lee_nada_y_si_no_lo_anuncia_se_corta_al_pasarse() {
        Expect.thrown(DataBufferLimitException.class, () -> receive("/api/v1/savings/goals/x/cover", 20, true));
        assertThat(sent).hasValue(0);
        Expect.thrown(DataBufferLimitException.class, () -> receive("/api/v1/savings/goals/x/cover", 20, false));
        assertThat(sent).hasValue(7L * MB);
        Expect.thrown(DataBufferLimitException.class, () -> receive("/api/v1/auth/login", 2, true));
        Expect.thrown(DataBufferLimitException.class, () -> receive("/api/v1/imports/x/confirm", 11, true));
    }
}
