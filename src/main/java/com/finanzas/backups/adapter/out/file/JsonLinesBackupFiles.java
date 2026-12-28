package com.finanzas.backups.adapter.out.file;

import com.finanzas.backups.application.port.out.BackupFiles;
import com.finanzas.backups.domain.Backup;
import com.finanzas.shared.web.Downloads;
import java.util.Map;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@Component
class JsonLinesBackupFiles implements BackupFiles {

    private final JsonMapper json;
    private final ObjectReader reader;

    JsonLinesBackupFiles(JsonMapper json) {
        this.json = json;
        this.reader = json.readerFor(new TypeReference<Map<String, Object>>() { })
                .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS, DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    @Override
    public String line(Map<String, ?> values) {
        return json.writeValueAsString(values);
    }

    @Override
    public Map<String, Object> read(String line) {
        try {
            Map<String, Object> values = reader.readValue(line);
            if (values != null) {
                return values;
            }
        } catch (JacksonException e) {
            // Sigue abajo: el detalle del lector llevaría datos del archivo
        }
        throw Backup.invalid("no es una copia de esta aplicación");
    }

    @Override
    public Mono<Written> write(Flux<String> lines) {
        return Downloads.write(lines.map(line -> line + "\n"), Backup.MAX_BYTES, Backup::tooLarge)
                .map(file -> new Written(file.size(), file.content()));
    }
}
