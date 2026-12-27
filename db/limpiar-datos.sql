-- =====================================================================
-- limpiar-datos.sql : vacía TODAS las tablas y conserva su estructura. Solo desarrollo: no se puede deshacer.
-- Se borran también las cuentas de usuario: después hay que registrarse otra vez. No hace falta reiniciar el API.
--   PowerShell:  Get-Content db\limpiar-datos.sql -Raw | docker exec -i finanzas-postgres psql -U finanzas -d finanzas
--   Git Bash:    docker exec -i finanzas-postgres psql -U finanzas -d finanzas < db/limpiar-datos.sql
-- =====================================================================
DO $$
DECLARE
    tablas text;
BEGIN
    -- Sin la de Flyway: con ella vacía intentaría crear otra vez las tablas al arrancar
    SELECT string_agg(format('%I.%I', schemaname, tablename), ', ') INTO tablas
    FROM pg_tables
    WHERE schemaname = 'public' AND tablename <> 'flyway_schema_history';
    EXECUTE 'TRUNCATE TABLE ' || tablas || ' RESTART IDENTITY CASCADE';
END $$;
