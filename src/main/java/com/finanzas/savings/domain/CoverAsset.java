package com.finanzas.savings.domain;

import com.finanzas.shared.domain.BusinessRuleException;
import java.util.UUID;

/** La foto de una meta. {@code id} cambia con cada foto: sirve para saber si la copia del cliente sigue vigente. */
public record CoverAsset(UUID id, String mime, byte[] content) {

    public static final int MAX_BYTES = 5 * 1024 * 1024;

    /** Todas las fotos de un espacio: muy por encima de lo normal, para que nadie llene la base él solo. */
    public static final long MAX_PER_SPACE = 100L * 1024 * 1024;

    /** @param others lo que ocupan las demás fotos del espacio */
    public void requireRoom(long others) {
        if (others + content.length > MAX_PER_SPACE) {
            throw new BusinessRuleException("FILE_TOO_LARGE", "Las fotos de este espacio ya ocupan 100 MB. Quita alguna para subir otra");
        }
    }

    /** Comprueba tamaño y formato. */
    public static CoverAsset of(byte[] content) {
        if (content.length > MAX_BYTES) {
            throw tooLarge();
        }
        return new CoverAsset(UUID.randomUUID(), ImageType.detect(content).mime(), content);
    }

    public static BusinessRuleException tooLarge() {
        return new BusinessRuleException("FILE_TOO_LARGE", "La foto puede pesar hasta 5 MB");
    }
}
