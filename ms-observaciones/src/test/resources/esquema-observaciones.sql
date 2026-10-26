-- Solo para Testcontainers: reproduce el esquema propio de infra/postgres/init/01-esquemas.sql
CREATE SCHEMA observaciones;
ALTER ROLE CURRENT_USER SET search_path TO observaciones;
