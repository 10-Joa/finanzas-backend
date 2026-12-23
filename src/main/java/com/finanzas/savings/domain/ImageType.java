package com.finanzas.savings.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import java.util.Arrays;

/** Formatos de foto admitidos. Se reconocen por el contenido: ni la extensión ni el tipo que declara el cliente cuentan. */
public enum ImageType {
    JPEG("image/jpeg"), PNG("image/png"), WEBP("image/webp");

    private static final byte[] JPEG_START = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] PNG_START = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
    private static final byte[] RIFF = {'R', 'I', 'F', 'F'};
    private static final byte[] WEBP_MARK = {'W', 'E', 'B', 'P'};
    private static final int WEBP_MARK_AT = 8;

    private final String mime;

    ImageType(String mime) {
        this.mime = mime;
    }

    public static ImageType detect(byte[] content) {
        if (has(content, JPEG_START, 0)) {
            return JPEG;
        }
        if (has(content, PNG_START, 0)) {
            return PNG;
        }
        if (has(content, RIFF, 0) && has(content, WEBP_MARK, WEBP_MARK_AT)) {
            return WEBP;
        }
        throw new BusinessRuleException("FILE_TYPE_NOT_ALLOWED", "La foto debe ser JPEG, PNG o WebP");
    }

    public String mime() {
        return mime;
    }

    private static boolean has(byte[] content, byte[] mark, int at) {
        return content.length >= at + mark.length
                && Arrays.equals(content, at, at + mark.length, mark, 0, mark.length);
    }
}
