package com.finanzas.shared.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class EventMetadataTest {

    @AfterEach
    void clean() {
        MDC.clear();
    }

    @Test
    void lee_requestid_userid_y_workspaceid_del_mdc() {
        MDC.put("requestId", "req-1");
        MDC.put("userId", "11111111-1111-4111-8111-111111111111");
        MDC.put("workspaceId", "22222222-2222-4222-8222-222222222222");

        EventMetadata meta = EventMetadata.current();

        assertThat(meta.requestId()).isEqualTo("req-1");
        assertThat(meta.userId()).isEqualTo("11111111-1111-4111-8111-111111111111");
        assertThat(meta.workspaceId()).isEqualTo("22222222-2222-4222-8222-222222222222");
    }

    @Test
    void sin_nada_en_el_mdc_los_campos_son_null() {
        EventMetadata meta = EventMetadata.current();
        assertThat(meta.requestId()).isNull();
        assertThat(meta.userId()).isNull();
        assertThat(meta.workspaceId()).isNull();
    }
}
