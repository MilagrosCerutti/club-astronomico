package ar.edu.utn.frc.club.observaciones.reserva;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;

import java.net.URI;
import java.util.List;
import java.util.Set;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ar.edu.utn.frc.club.commons.seguridad.Roles;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaDTO;
import ar.edu.utn.frc.club.observaciones.reserva.dto.ReservaPedido;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Rutas y rol del Anexo A.5. El socio es siempre el sub del token (proceso A, paso 1). Acá se controla solo el rol:
 * que la reserva sea del socio lo controla ReservaService, que es quien la lee (R15). Los errores los traduce commons.
 * <p>
 * Swagger (etapa 11; documento 17 de D, sección 4):
 * <ul>
 * <li>los roles van escritos a mano al final de cada descripción, con el texto de A.5;</li>
 * <li>cada @ApiResponse declara el éxito y los errores que docs/errores.md tiene para ese endpoint. No se declaran los
 * genéricos de commons que no están en A.4 (404 de ruta, 405, 415, 500), que valen igual para cualquier endpoint;</li>
 * <li>el éxito declara application/json con su esquema: sin content, springdoc pone el tipo comodín (asterisco
 * barra asterisco);</li>
 * <li>los errores llevan content con solo el tipo application/problem+json. Sin eso, springdoc les pone el esquema del
 * éxito (un 404 diría que devuelve una ReservaDTO), y con el esquema de ProblemDetail mostraría codigo y errores dentro
 * de un campo "properties", cuando van al mismo nivel que status (A.4).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/reservas")
@Tag(name = "Reservas", description = "Crear y modificar reservas (proceso A), y consultarlas y cancelarlas (R15)")
public class ReservaController {

    /** Decisión 0014, punto 4: con cualquiera de estos dos roles ve todas, aunque también tenga SOCIO. */
    private static final Set<String> AUTORIDADES_QUE_VEN_TODAS =
            Set.of(Roles.PREFIJO + Roles.INSTRUCTOR, Roles.PREFIJO + Roles.COMISION);

    // Textos de las respuestas que se repiten. Son constantes porque una anotación solo acepta valores fijos.

    static final String NO_AUTENTICADO = "NO_AUTENTICADO: sin token, o con un token vencido o inválido";
    private static final String ID_INVALIDO = "VALIDACION: el id no es un número (errores: campo id)";
    private static final String CUERPO_INVALIDO = "VALIDACION, con errores: [{campo, mensaje}]: falta equipoId, "
            + "objetoId, inicio o fin; el inicio o el fin no están en un minuto exacto (instantesEnMinutoExacto); el "
            + "inicio no es anterior al fin (inicioAnteriorAlFin). Un cuerpo que no se puede leer (JSON mal formado o "
            + "un tipo equivocado) también es 400";
    private static final String NO_ENCONTRADOS_DEL_PEDIDO = "EQUIPO_NO_ENCONTRADO, OBJETO_NO_ENCONTRADO o "
            + "SITIO_NO_ENCONTRADO";
    private static final String REGLAS_PROCESO_A = "Regla de negocio, con codigo y regla: R1_SOCIO_NO_HABILITADO, "
            + "R2_CUPO_AGOTADO, R3_SIN_HABILITACION, R5_EQUIPO_NO_OPERATIVO, R5_EQUIPO_NO_APTO, R8_ALTURA_MINIMA, "
            + "R9_SOL_ALTO, R10_LUNA_DESFAVORABLE, R11_CLIMA_DESFAVORABLE, R13_ANTICIPACION o R13_DURACION";
    private static final String SOLAPAMIENTO = "SOLAPAMIENTO (R17): el equipo ya tiene otra reserva activa o está en "
            + "una noche pública en esa franja";
    private static final String CONCURRENTE = "MODIFICACION_CONCURRENTE: otro pedido cambió la misma reserva a la "
            + "vez; se puede reintentar";
    private static final String SERVICIOS_CAIDOS = "SERVICIO_NO_DISPONIBLE: ms-socios o ms-equipamiento no responden";

    private final ReservaService servicio;

    public ReservaController(ReservaService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Listar reservas",
            description = "Ordenadas por id.\n\nRoles: SOCIO (solo las propias), INSTRUCTOR y COMISION (todas)")
    @ApiResponse(responseCode = "200", description = "Las reservas, ordenadas por id (lista vacía si no hay)",
            content = @Content(mediaType = APPLICATION_JSON_VALUE,
                    array = @ArraySchema(schema = @Schema(implementation = ReservaDTO.class))))
    @ApiResponse(responseCode = "401", description = NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "403", description = "PROHIBIDO: un rol que no puede consultar reservas",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public List<ReservaDTO> listar(@AuthenticationPrincipal Jwt jwt, Authentication autenticacion) {
        return servicio.listar(jwt.getSubject(), veTodas(autenticacion));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SOCIO', 'INSTRUCTOR', 'COMISION')")
    @Operation(summary = "Consultar una reserva",
            description = "Roles: SOCIO (solo la propia: si es ajena, 403), INSTRUCTOR y COMISION (cualquiera)")
    @ApiResponse(responseCode = "200", description = "La reserva",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReservaDTO.class)))
    @ApiResponse(responseCode = "400", description = ID_INVALIDO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "401", description = NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "403", description = "PROHIBIDO: un rol que no puede consultar reservas, o un SOCIO "
            + "que consulta una reserva ajena", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "404", description = "RESERVA_NO_ENCONTRADA",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public ReservaDTO consultar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                Authentication autenticacion) {
        return servicio.consultar(id, jwt.getSubject(), veTodas(autenticacion));
    }

    /** Se calcula acá para que el servicio no dependa de Spring Security (decisión 0014, punto 10). */
    private static boolean veTodas(Authentication autenticacion) {
        return autenticacion.getAuthorities().stream()
                .anyMatch(autoridad -> AUTORIDADES_QUE_VEN_TODAS.contains(autoridad.getAuthority()));
    }

    @PostMapping
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Crear una reserva",
            description = "Queda CONFIRMADA o CONDICIONAL, o se rechaza con la regla que no se cumple.\n\nRoles: SOCIO")
    @ApiResponse(responseCode = "201", description = "Reserva CONFIRMADA o CONDICIONAL; Location con su URL",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReservaDTO.class)))
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "401", description = NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "403", description = "PROHIBIDO: el rol no es SOCIO",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "404", description = NO_ENCONTRADOS_DEL_PEDIDO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "409", description = SOLAPAMIENTO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "422", description = REGLAS_PROCESO_A,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "503", description = SERVICIOS_CAIDOS,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public ResponseEntity<ReservaDTO> crear(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ReservaPedido pedido) {
        ReservaDTO creada = servicio.crear(jwt.getSubject(), pedido);
        return ResponseEntity.created(URI.create("/api/reservas/" + creada.id())).body(creada);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Modificar una reserva propia",
            description = "Solo CONFIRMADA o CONDICIONAL, con el inicio actual y el nuevo a 2 h o más. Si falla, queda "
                    + "como estaba.\n\nRoles: SOCIO dueño")
    @ApiResponse(responseCode = "200", description = "La reserva modificada, CONFIRMADA o CONDICIONAL",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReservaDTO.class)))
    @ApiResponse(responseCode = "400", description = CUERPO_INVALIDO + "; o " + ID_INVALIDO + ". El cuerpo se valida "
            + "antes de buscar la reserva: con el inicio igual o posterior al fin sale 400, aunque la reserva no "
            + "exista, sea ajena o no se pueda modificar", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "401", description = NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "403", description = "PROHIBIDO: el rol no es SOCIO, o la reserva es de otro socio",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "404", description = "RESERVA_NO_ENCONTRADA, " + NO_ENCONTRADOS_DEL_PEDIDO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "409", description = "TRANSICION_INVALIDA: la reserva no está CONFIRMADA ni "
            + "CONDICIONAL; " + SOLAPAMIENTO + "; " + CONCURRENTE,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "422", description = "R15_FUERA_DE_PLAZO: faltan menos de 2 h para el inicio actual; "
            + REGLAS_PROCESO_A, content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "503", description = SERVICIOS_CAIDOS,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public ReservaDTO modificar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                @Valid @RequestBody ReservaPedido pedido) {
        return servicio.modificar(id, jwt.getSubject(), pedido);
    }

    /**
     * Sin cuerpo: el motivo es siempre SOCIO (decisión 0014, punto 2). No recibe los roles: cancelar es solo del SOCIO
     * dueño, sin importar qué otros roles tenga (punto 4).
     */
    @PostMapping("/{id}/cancelacion")
    @PreAuthorize("hasRole('SOCIO')")
    @Operation(summary = "Cancelar una reserva propia",
            description = "Solo antes de que empiece. Con menos de 3 h cuenta como inasistencia, salvo con la "
                    + "advertencia CLIMA_DESFAVORABLE o en REACOMODO_PENDIENTE. Sin cuerpo.\n\nRoles: SOCIO dueño")
    @ApiResponse(responseCode = "200", description = "La reserva CANCELADA, con motivo SOCIO",
            content = @Content(mediaType = APPLICATION_JSON_VALUE, schema = @Schema(implementation = ReservaDTO.class)))
    @ApiResponse(responseCode = "400", description = ID_INVALIDO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "401", description = NO_AUTENTICADO,
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "403", description = "PROHIBIDO: el rol no es SOCIO, o la reserva es de otro socio",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "404", description = "RESERVA_NO_ENCONTRADA; o SOCIO_NO_ENCONTRADO, si ms-socios no "
            + "conoce al socio al registrar la inasistencia de una cancelación tardía",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "409", description = "TRANSICION_INVALIDA: la reserva está en un estado que no se "
            + "puede cancelar; " + CONCURRENTE, content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "422", description = "R15_FUERA_DE_PLAZO: la reserva ya empezó",
            content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    @ApiResponse(responseCode = "503", description = "SERVICIO_NO_DISPONIBLE: ms-socios no responde al registrar la "
            + "inasistencia de una cancelación tardía", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE))
    public ReservaDTO cancelar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return servicio.cancelar(id, jwt.getSubject());
    }
}
