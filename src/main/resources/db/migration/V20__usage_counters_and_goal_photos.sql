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
