-- El color de la app que eligió la persona (ADR 0040). Solo añade: quien ya tenía cuenta sigue en verde.
ALTER TABLE users ADD COLUMN accent_color text NOT NULL DEFAULT 'GREEN'
    CHECK (accent_color IN ('GREEN', 'TEAL', 'BLUE', 'INDIGO', 'PURPLE', 'PINK', 'TERRACOTTA', 'GRAPHITE'));
