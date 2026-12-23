package com.finanzas.imports.application.port.out;

import com.finanzas.imports.domain.SourceTable;

/** Lee un archivo como tabla. El formato se reconoce por el contenido, no por la extensión. */
public interface ImportParser {

    SourceTable parse(byte[] content);
}
