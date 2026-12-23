package com.finanzas.imports.adapter.out.parser;

import com.finanzas.imports.application.port.out.ImportParser;
import com.finanzas.imports.domain.SourceTable;
import java.util.Arrays;
import org.springframework.stereotype.Component;

/** Elige el lector por el contenido del archivo. */
@Component
class DetectingImportParser implements ImportParser {

    private static final byte[] ZIP = {'P', 'K', 3, 4};
    private static final byte[] OLD_OFFICE = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};

    @Override
    public SourceTable parse(byte[] content) {
        if (content.length > SourceTable.MAX_BYTES) {
            throw SourceTable.tooLarge();
        }
        if (startsWith(content, ZIP)) {
            return XlsxReader.read(content);
        }
        if (startsWith(content, OLD_OFFICE)) {
            throw SourceTable.notAllowed("Es un Excel antiguo (.xls): guárdalo como .xlsx o como CSV");
        }
        return CsvReader.read(content);
    }

    private static boolean startsWith(byte[] content, byte[] mark) {
        return content.length >= mark.length && Arrays.equals(content, 0, mark.length, mark, 0, mark.length);
    }
}
