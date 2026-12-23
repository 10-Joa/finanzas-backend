package com.finanzas.imports.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.ConflictException;
import com.finanzas.shared.domain.UserId;
import com.finanzas.shared.domain.WorkspaceId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ImportBatchTest {

    private static ImportBatch batch(String name) {
        return ImportBatch.previewed(new WorkspaceId(UUID.randomUUID()), name, new UserId(UUID.randomUUID()),
                List.of(new ImportRow(1, Map.of(), RowStatus.OK, null, null), new ImportRow(2, Map.of(), RowStatus.DUPLICATE, null, null),
                        ImportRow.error(3, Map.of(), "mal"), ImportRow.error(4, Map.of(), "mal")));
    }

    @Test
    void cuenta_las_filas_y_limpia_el_nombre() {
        ImportBatch b = batch("C:\\Users\\ana\\mis movimientos.csv");
        assertThat(b.fileName()).isEqualTo("mis movimientos.csv");
        assertThat(List.of(b.totalRows(), b.okRows(), b.duplicateRows(), b.errorRows())).containsExactly(4, 1, 1, 2);
        assertThat(batch("../../etc/passwd").fileName()).isEqualTo("passwd");
        assertThat(batch(null).fileName()).isEqualTo("archivo");
        assertThat(batch("a".repeat(500)).fileName()).hasSize(200);
    }

    @Test
    void solo_admite_los_pasos_en_orden() {
        ImportBatch confirmed = batch("a.csv").confirmed(List.of());
        assertThat(Expect.thrown(ConflictException.class, () -> confirmed.confirmed(List.of())).code()).isEqualTo("IMPORT_INVALID_STATE");
        ImportBatch undone = confirmed.undone();
        Expect.thrown(ConflictException.class, undone::undone);
        Expect.thrown(ConflictException.class, () -> undone.confirmed(List.of()));
        assertThat(batch("a.csv").undone().status()).isEqualTo(ImportStatus.UNDONE);
    }
}
