-- Solo para Testcontainers: reproduce el esquema propio de infra/postgres/init/01-esquemas.sql
CREATE SCHEMA equipamiento;
ALTER ROLE CURRENT_USER SET search_path TO equipamiento;
