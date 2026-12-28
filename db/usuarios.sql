-- El usuario con el que se conecta el API: lee y escribe datos, pero no puede crear, cambiar ni borrar tablas.
-- Las migraciones usan otro, el dueño de las tablas.
--
-- Ejecútalo con psql, conectado como ese dueño. Se puede repetir: sirve también para cambiar la contraseña.
-- El usuario y su contraseña se leen de DB_USER y DB_PASSWORD. Los comandos están en db/README.md.
\set ON_ERROR_STOP on
\getenv app_user DB_USER
\getenv app_password DB_PASSWORD
\if :{?app_user}
\else
  \warn 'Falta DB_USER'
  SELECT 1/0;
\endif
\if :{?app_password}
\else
  \warn 'Falta DB_PASSWORD'
  SELECT 1/0;
\endif

BEGIN;
SELECT format('CREATE ROLE %I', :'app_user') WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = :'app_user') \gexec
ALTER ROLE :"app_user" WITH LOGIN PASSWORD :'app_password';

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
SELECT format('GRANT CONNECT ON DATABASE %I TO %I', current_database(), :'app_user') \gexec
GRANT USAGE ON SCHEMA public TO :"app_user";
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO :"app_user";
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO :"app_user";

-- Y sobre las tablas que creen las próximas migraciones
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO :"app_user";
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO :"app_user";

-- El historial de versiones es solo de las migraciones (si la base aún está vacía, repite el script tras el primer arranque)
SELECT format('REVOKE ALL ON flyway_schema_history FROM %I', :'app_user') WHERE to_regclass('public.flyway_schema_history') IS NOT NULL \gexec
COMMIT;
