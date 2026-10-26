-- Datos de prueba del plan 2.8. Repetir el arranque no duplica filas ni pisa cambios.
INSERT INTO observaciones.sitio_observacion (id, nombre, latitud, longitud, altitud_metros)
VALUES (1, 'Sitio del club', -34.6037, -58.3816, 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO observaciones.objeto_celeste
    (id, nombre, fuente, categoria, horizons_id, ascension_recta_grados, declinacion_grados)
VALUES
    (1, 'Luna', 'HORIZONS', 'BRILLANTE', '301', NULL, NULL),
    (2, 'Marte', 'HORIZONS', 'BRILLANTE', '499', NULL, NULL),
    (3, 'Júpiter', 'HORIZONS', 'BRILLANTE', '599', NULL, NULL),
    (4, 'Saturno', 'HORIZONS', 'BRILLANTE', '699', NULL, NULL),
    (5, 'M31 (Andrómeda)', 'CATALOGO', 'CIELO_PROFUNDO', NULL, 10.68333333, 41.26666667),
    (6, 'M42 (Orión)', 'CATALOGO', 'CIELO_PROFUNDO', NULL, 83.82083333, -5.38333333),
    (7, 'M8 (Laguna)', 'CATALOGO', 'CIELO_PROFUNDO', NULL, 270.90416667, -24.38333333),
    (8, 'M13 (Hércules)', 'CATALOGO', 'CIELO_PROFUNDO', NULL, 250.42083333, 36.46666667),
    (9, 'M104 (Sombrero)', 'CATALOGO', 'CIELO_PROFUNDO', NULL, 189.99583333, -11.61666667)
ON CONFLICT (id) DO NOTHING;

SELECT setval(pg_get_serial_sequence('observaciones.sitio_observacion', 'id'),
              (SELECT MAX(id) FROM observaciones.sitio_observacion));
SELECT setval(pg_get_serial_sequence('observaciones.objeto_celeste', 'id'),
              (SELECT MAX(id) FROM observaciones.objeto_celeste));
