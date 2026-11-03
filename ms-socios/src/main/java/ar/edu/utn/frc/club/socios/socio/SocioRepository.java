package ar.edu.utn.frc.club.socios.socio;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

/** El id es el sub del JWT (String). */
public interface SocioRepository extends JpaRepository<Socio, String> {

    /**
     * SELECT ... FOR UPDATE: bloquea la fila del socio hasta que termine la transacción. Dos inasistencias del mismo
     * socio se registran de a una, así R4 cuenta bien (documento 05, 4.3). Las lecturas comunes no esperan.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Socio s where s.id = :id")
    Optional<Socio> buscarParaActualizar(@Param("id") String id);
}
