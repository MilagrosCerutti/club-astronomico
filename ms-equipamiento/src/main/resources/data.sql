-- Equipos de prueba (plan 2.8). Lo ejecuta Spring en cada arranque, después de Hibernate (plan 2.7).
-- ON CONFLICT DO NOTHING: si el equipo ya existe no se pisa, así un reinicio conserva las horas y el estado.
-- Sin esquema en los nombres: currentSchema=equipamiento en la URL.
-- version = 0: la columna del bloqueo optimista (@Version) no admite null
INSERT INTO equipo (id, nombre, tipo, aptitud, habilitacion_requerida, umbral_viento_kmh, horas_uso, horas_mantenimiento, estado, version) VALUES
    (1, 'Telescopio principal 300 mm', 'TELESCOPIO', 'AMBAS', 'AVANZADA', 25, 0, 40, 'OPERATIVO', 0),
    (2, 'Refractor 80 mm', 'TELESCOPIO', 'PLANETARIA', 'BASICA', 30, 0, 60, 'OPERATIVO', 0),
    (3, 'Dobson 200 mm A', 'TELESCOPIO', 'CIELO_PROFUNDO', 'BASICA', 20, 0, 40, 'OPERATIVO', 0),
    (4, 'Dobson 200 mm B', 'TELESCOPIO', 'CIELO_PROFUNDO', 'BASICA', 20, 0, 40, 'OPERATIVO', 0),
    (5, 'Cámara de astrofotografía (montada en su telescopio)', 'CAMARA', 'CIELO_PROFUNDO', 'AVANZADA', 20, 0, 80, 'OPERATIVO', 0)
ON CONFLICT (id) DO NOTHING;

-- Los ids se insertaron a mano: la secuencia no avanzó sola y el primer POST chocaría con el 1 (plan 2.7)
SELECT setval(pg_get_serial_sequence('equipo', 'id'), (SELECT MAX(id) FROM equipo));
