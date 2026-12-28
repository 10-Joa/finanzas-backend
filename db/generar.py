"""Escribe los scripts para crear o actualizar la base A MANO, a partir de las migraciones: así nunca dicen otra cosa.
Uso, desde la raíz del repositorio y tras añadir una migración:  python db/generar.py"""
import re, zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
FIRST_CHANGE = 10  # Lo anterior solo existe junto, en finanzas-schema.sql
HISTORY = """CREATE TABLE flyway_schema_history (
    installed_rank integer       NOT NULL,
    version        varchar(50),
    description    varchar(200)  NOT NULL,
    type           varchar(20)   NOT NULL,
    script         varchar(1000) NOT NULL,
    checksum       integer,
    installed_by   varchar(100)  NOT NULL,
    installed_on   timestamp     NOT NULL DEFAULT now(),
    execution_time integer       NOT NULL,
    success        boolean       NOT NULL
);
ALTER TABLE flyway_schema_history ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);
CREATE INDEX flyway_schema_history_s_idx ON flyway_schema_history (success);
"""
RULE = "-- " + "=" * 69 + "\n"

class Migration:
    def __init__(self, path):
        self.file = path.name
        self.version, words = re.fullmatch(r"V(\d+)__(\w+)\.sql", path.name).groups()
        self.version, self.description = int(self.version), words.replace("_", " ")
        self.sql = path.read_text(encoding="utf-8").strip("\n") + "\n"
        # El mismo cálculo que Flyway: cada línea, sin su salto
        crc = 0
        for line in path.read_text(encoding="utf-8").splitlines(): crc = zlib.crc32(line.encode("utf-8"), crc)
        self.checksum = crc - 2**32 if crc >= 2**31 else crc

    def applied(self):
        return ("INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)\n"
                f"SELECT coalesce(max(installed_rank), 0) + 1, '{self.version}', '{self.description}', 'SQL', '{self.file}', {self.checksum}, current_user, 0, true FROM flyway_schema_history;\n")

def schema(migrations):
    last = migrations[-1].version
    text = RULE + f"""-- finanzas-schema.sql : crea TODA la base de Finanzas Personales, de la V1 a la V{last}, sin arrancar el backend.
-- Lo escribe db/generar.py a partir de las migraciones: no lo edites a mano.
--
-- Necesita una base vacía. Cómo crearla y ejecutar esto, paso a paso: db/README.md
-- Es todo o nada: si algo falla, no queda nada a medias.
""" + RULE + "BEGIN;\n\n-- Qué versiones tiene esta base. El backend la lee al arrancar y así no repite lo que ya está\n" + HISTORY
    for m in migrations:
        text += f"\n\n-- ---------------------------------------------------------------------\n-- {m.file}\n-- ---------------------------------------------------------------------\n{m.sql}\n{m.applied()}"
    return text + "\nCOMMIT;\n"

def change(m):
    return RULE + f"""-- Actualiza a mano una base que está en la V{m.version - 1}: la deja en la V{m.version}. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
""" + RULE + f"""BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '{m.version}') THEN
        RAISE EXCEPTION 'La V{m.version} ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '{m.version - 1}') THEN
        RAISE EXCEPTION 'Antes de la V{m.version} falta aplicar la V{m.version - 1}';
    END IF;
END $$;

{m.sql}
{m.applied()}
COMMIT;
"""

migrations = sorted(map(Migration, (ROOT / "src/main/resources/db/migration").glob("V*.sql")), key=lambda m: m.version)
(ROOT / "db/finanzas-schema.sql").write_text(schema(migrations), encoding="utf-8", newline="\n")
for m in migrations:
    if m.version >= FIRST_CHANGE:
        (ROOT / "db/cambios" / m.file).write_text(change(m), encoding="utf-8", newline="\n")
print(f"Escrito hasta la V{migrations[-1].version}")
