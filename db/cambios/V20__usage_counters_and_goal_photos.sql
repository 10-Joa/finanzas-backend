-- =====================================================================
-- Actualiza a mano una base que está en la V19: la deja en la V20. No hace falta si arrancas el backend.
-- Lo escribe db/generar.py a partir de la migración: no lo edites a mano.
-- =====================================================================
BEGIN;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '20') THEN
        RAISE EXCEPTION 'La V20 ya está aplicada en esta base';
    ELSIF NOT EXISTS (SELECT 1 FROM flyway_schema_history WHERE version = '19') THEN
        RAISE EXCEPTION 'Antes de la V20 falta aplicar la V19';
    END IF;
END $$;

-- Lo usado de los límites diarios (correos, cargas de copias): sin esto, cada reinicio del servidor los pondría a cero.
CREATE TABLE usage_counters (
    limiter      varchar(40)  NOT NULL,
    key_hash     varchar(64)  NOT NULL,   -- nunca el correo ni la dirección IP: solo su huella
    window_start timestamptz  NOT NULL,
    uses         integer      NOT NULL,
    PRIMARY KEY (limiter, key_hash)
);

-- Las fotos de metas ya borradas, que no se ven en ningún sitio y ocupan espacio. Desde ahora se van con la meta.
WITH gone AS (
    UPDATE savings_goals SET cover_asset_id = NULL
    WHERE deleted_at IS NOT NULL AND cover_asset_id IS NOT NULL
    RETURNING id
)
SELECT count(*) FROM gone;
DELETE FROM assets a WHERE a.kind = 'GOAL_COVER' AND NOT EXISTS (SELECT 1 FROM savings_goals g WHERE g.cover_asset_id = a.id);

INSERT INTO flyway_schema_history (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
SELECT coalesce(max(installed_rank), 0) + 1, '20', 'usage counters and goal photos', 'SQL', 'V20__usage_counters_and_goal_photos.sql', -1272407297, current_user, 0, true FROM flyway_schema_history;

COMMIT;
