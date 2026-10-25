package ar.edu.utn.frc.club.equipamiento.equipo;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EquipoRepository extends JpaRepository<Equipo, Long> {

    List<Equipo> findAllByOrderByIdAsc();

    /**
     * GET /internal/equipos (Anexo A.3). tipo y estado null = sin filtro. aptitudes trae siempre
     * los valores a aceptar (Aptitud.compatibles(), o todos si no se filtra), así la consulta no
     * tiene que saber que AMBAS sirve para todo. Ordenada por id: C.4 elige el de menor id.
     */
    @Query("""
            select e from Equipo e
            where (:tipo is null or e.tipo = :tipo)
              and (:estado is null or e.estado = :estado)
              and e.aptitud in :aptitudes
            order by e.id
            """)
    List<Equipo> buscar(@Param("tipo") TipoEquipo tipo,
                        @Param("aptitudes") Collection<Aptitud> aptitudes,
                        @Param("estado") EstadoEquipo estado);
}
