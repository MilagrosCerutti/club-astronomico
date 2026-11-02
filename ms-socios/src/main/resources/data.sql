-- Socios de prueba (plan 2.8): los seis usuarios del realm con rol SOCIO, con el mismo sub, así el token coincide
-- con el socio (plan 8.4). Instructores, comisión y visitante no son socios. Nombres: firstName y lastName del realm.
-- Lo ejecuta Spring en cada arranque, después de Hibernate (plan 2.7). En los tests no corre, salvo en DatosDePruebaTest
-- (src/test/resources/application.properties).
-- ON CONFLICT DO NOTHING: si la fila ya existe no se pisa, así un reinicio conserva las filas modificadas (etapa 4
-- de 8.2). Las borradas, en cambio, vuelven: si se borra una fila con un id de este archivo, el próximo arranque la
-- crea de nuevo (la suspensión 1, con fechas nuevas).
-- Sin esquema en los nombres: currentSchema=socios en la URL.
INSERT INTO socio (id, nombre, categoria, estado, cuota_al_dia) VALUES
    ('11111111-1111-1111-1111-111111111111', 'Socio Inicial', 'INICIAL', 'ACTIVO', true),
    ('22222222-2222-2222-2222-222222222222', 'Socio Pleno', 'PLENO', 'ACTIVO', true),
    ('33333333-3333-3333-3333-333333333333', 'Socio Investigador', 'INVESTIGADOR', 'ACTIVO', true),
    ('44444444-4444-4444-4444-444444444444', 'Socio Moroso', 'PLENO', 'ACTIVO', false),
    ('55555555-5555-5555-5555-555555555555', 'Socio Suspendido', 'PLENO', 'ACTIVO', true),
    ('aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'Socio Inactivo', 'PLENO', 'INACTIVO', true)
ON CONFLICT (id) DO NOTHING;

INSERT INTO habilitacion (id, socio_id, tipo, fecha) VALUES
    (1, '11111111-1111-1111-1111-111111111111', 'BASICA', now()),
    (2, '22222222-2222-2222-2222-222222222222', 'BASICA', now()),
    (3, '33333333-3333-3333-3333-333333333333', 'AVANZADA', now()),
    (4, '44444444-4444-4444-4444-444444444444', 'BASICA', now()),
    (5, '55555555-5555-5555-5555-555555555555', 'BASICA', now()),
    (6, 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa', 'BASICA', now())
ON CONFLICT (id) DO NOTHING;

-- socio.suspendido: desde now() hasta now() + 30 días (plan 2.8). Con DO NOTHING las fechas quedan fijas desde la
-- primera carga: si el volumen vive más de 30 días, deja de estar suspendido hasta un docker compose down -v.
INSERT INTO suspension (id, socio_id, desde, hasta) VALUES
    (1, '55555555-5555-5555-5555-555555555555', now(), now() + interval '30 days')
ON CONFLICT (id) DO NOTHING;

-- Los ids se insertaron a mano: la secuencia no avanzó sola y el primer alta chocaría con el 1 (plan 2.7)
SELECT setval(pg_get_serial_sequence('habilitacion', 'id'), (SELECT MAX(id) FROM habilitacion));
SELECT setval(pg_get_serial_sequence('suspension', 'id'), (SELECT MAX(id) FROM suspension));
