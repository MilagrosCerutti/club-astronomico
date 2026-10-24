-- Script de inicio de PostgreSQL (plan v2, 2.7; variables de la decisión 0001).
-- Lo ejecuta la imagen oficial con psql, conectada a la base club, SOLO cuando el
-- volumen de datos está vacío. Para volver a ejecutarlo: docker compose down -v
--
-- Usuarios y contraseñas no están escritos acá: \getenv (psql 15+) los lee de las
-- variables de entorno que docker-compose.yml le pasa al contenedor desde el .env.

\getenv socios_user SOCIOS_DB_USER
\getenv socios_password SOCIOS_DB_PASSWORD
\getenv equipamiento_user EQUIPAMIENTO_DB_USER
\getenv equipamiento_password EQUIPAMIENTO_DB_PASSWORD
\getenv observaciones_user OBSERVACIONES_DB_USER
\getenv observaciones_password OBSERVACIONES_DB_PASSWORD
\getenv keycloak_user KEYCLOAK_DB_USER
\getenv keycloak_password KEYCLOAK_DB_PASSWORD

-- Base club: por defecto cualquier usuario (PUBLIC) puede conectarse; solo entran los tres servicios.
REVOKE ALL ON DATABASE club FROM PUBLIC;

-- Un usuario por esquema, dueño de su esquema. Sin permisos sobre los otros:
-- un usuario no puede entrar al esquema de otro dueño si no se le da USAGE.
CREATE ROLE :"socios_user" LOGIN PASSWORD :'socios_password';
CREATE SCHEMA socios AUTHORIZATION :"socios_user";
GRANT CONNECT ON DATABASE club TO :"socios_user";

CREATE ROLE :"equipamiento_user" LOGIN PASSWORD :'equipamiento_password';
CREATE SCHEMA equipamiento AUTHORIZATION :"equipamiento_user";
GRANT CONNECT ON DATABASE club TO :"equipamiento_user";

CREATE ROLE :"observaciones_user" LOGIN PASSWORD :'observaciones_password';
CREATE SCHEMA observaciones AUTHORIZATION :"observaciones_user";
GRANT CONNECT ON DATABASE club TO :"observaciones_user";

-- Base keycloak, aparte de club (plan 2.1). Su dueño es el único que se conecta.
CREATE ROLE :"keycloak_user" LOGIN PASSWORD :'keycloak_password';
CREATE DATABASE keycloak OWNER :"keycloak_user";
REVOKE ALL ON DATABASE keycloak FROM PUBLIC;
