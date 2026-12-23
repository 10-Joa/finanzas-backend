package com.finanzas.savings.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.finanzas.identity.support.Expect;
import com.finanzas.shared.domain.BusinessRuleException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class CoverAssetTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0};

    private static String rejected(byte[] content) {
        return Expect.thrown(BusinessRuleException.class, () -> CoverAsset.of(content)).code();
    }

    @Test
    void reconoce_el_formato_por_el_contenido() {
        assertThat(ImageType.detect(PNG)).isEqualTo(ImageType.PNG);
        assertThat(ImageType.detect(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0})).isEqualTo(ImageType.JPEG);
        assertThat(ImageType.detect("RIFF1234WEBPVP8L".getBytes(StandardCharsets.US_ASCII))).isEqualTo(ImageType.WEBP);
        for (String bad : new String[] {"", "RIFF1234WAVE", "RIFF", "GIF89a", "<svg xmlns=", "%PDF-1.7"}) {
            assertThat(rejected(bad.getBytes(StandardCharsets.US_ASCII))).isEqualTo("FILE_TYPE_NOT_ALLOWED");
        }
    }

    @Test
    void admite_hasta_cinco_megas() {
        CoverAsset cover = CoverAsset.of(Arrays.copyOf(PNG, 5 * 1024 * 1024));
        assertThat(cover.mime()).isEqualTo("image/png");
        assertThat(rejected(Arrays.copyOf(PNG, 5 * 1024 * 1024 + 1))).isEqualTo("FILE_TOO_LARGE");
    }
}
