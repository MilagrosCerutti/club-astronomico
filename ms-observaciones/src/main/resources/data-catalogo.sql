-- Dueña: C (catálogo).
-- Lo creó D en el esqueleto de ms-observaciones, sin datos, para que spring.sql.init.data-locations
-- lo encuentre (decisión 0005, punto 1). C lo completa con el sitio y los objetos de la sección 2.8
-- del plan (INSERT ... ON CONFLICT DO NOTHING y setval al final, plan 2.7).
--
-- SELECT 1 no hace nada: está solo porque Spring rechaza un script sin ninguna sentencia
-- (los comentarios no cuentan). C lo borra cuando agregue sus INSERT.
SELECT 1;
