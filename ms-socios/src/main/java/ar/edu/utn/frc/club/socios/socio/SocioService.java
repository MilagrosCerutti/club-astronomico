package ar.edu.utn.frc.club.socios.socio;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ar.edu.utn.frc.club.socios.socio.dto.SocioDTO;

/**
 * Consulta de socios (Anexo A.5; decisión 0022, punto 4). El permiso (rol, o el sub propio en /yo) ya lo controló
 * el @PreAuthorize del controller.
 */
@Service
public class SocioService {

    private final SocioRepository socios;

    public SocioService(SocioRepository socios) {
        this.socios = socios;
    }

    /** Todos, ordenados por id, sin filtros ni paginación (decisión 0022, punto 4). */
    @Transactional(readOnly = true)
    public List<SocioDTO> listar() {
        return socios.findAll(Sort.by("id")).stream().map(SocioDTO::de).toList();
    }

    /** Un socio INACTIVO se devuelve igual: el 404 es solo para un sub que no es socio. */
    @Transactional(readOnly = true)
    public SocioDTO obtener(String id) {
        return SocioDTO.de(socios.findById(id).orElseThrow(() -> new SocioNoEncontradoException(id)));
    }
}
