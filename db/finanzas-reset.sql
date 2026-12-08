-- =====================================================================
-- finanzas-reset.sql : BORRA todas las tablas y todos los datos del esquema public.
-- Úsalo solo en desarrollo, para volver a ejecutar finanzas-schema.sql desde cero.
--   docker cp finanzas-reset.sql finanzas-postgres:/tmp/finanzas-reset.sql
--   docker exec finanzas-postgres psql -U finanzas -d finanzas -f /tmp/finanzas-reset.sql
-- =====================================================================
DROP SCHEMA IF EXISTS public CASCADE;
CREATE SCHEMA public;
