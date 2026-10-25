package ar.edu.utn.frc.club.commons.error;

import java.net.URI;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Arma el ProblemDetail de todas las respuestas de error (Anexo A.4, decisión 0002).
 * Lo usan el manejador global y el AuthenticationEntryPoint y el AccessDeniedHandler de seguridad/,
 * para que el 401 y el 403 del filtro salgan iguales que los del manejador.
 * Spring serializa codigo, regla y errores al mismo nivel que status, siempre que el ObjectMapper
 * sea el que configura Spring.
 */
public final class Problemas {

    public static final String BASE_TIPO = "https://club-astronomico.local/errores/";

    private static final Comparator<ErrorCampo> POR_CAMPO =
            Comparator.comparing(ErrorCampo::campo).thenComparing(ErrorCampo::mensaje);

    private Problemas() {
    }

    /** ProblemDetail con type, title, status, detail, instance y codigo. */
    public static ProblemDetail crear(HttpStatusCode estado, String codigo, String detalle, String instancia) {
        Categoria categoria = Categoria.de(estado);
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setType(URI.create(BASE_TIPO + categoria.tipo));
        problema.setTitle(categoria.titulo);
        if (instancia != null) {
            problema.setInstance(URI.create(instancia));
        }
        problema.setProperty("codigo", codigo);
        return problema;
    }

    /** 422 con la regla violada: el único caso que lleva "regla". */
    public static ProblemDetail reglaNegocio(String regla, String codigo, String detalle, String instancia) {
        ProblemDetail problema = crear(HttpStatus.UNPROCESSABLE_ENTITY, codigo, detalle, instancia);
        problema.setProperty("regla", regla);
        return problema;
    }

    /** 400 VALIDACION con el detalle por campo, ordenado para que la respuesta sea siempre igual. */
    public static ProblemDetail validacion(String detalle, List<ErrorCampo> errores, String instancia) {
        ProblemDetail problema = crear(HttpStatus.BAD_REQUEST, CodigosError.VALIDACION, detalle, instancia);
        problema.setProperty("errores", errores.stream().sorted(POR_CAMPO).toList());
        return problema;
    }

    /** Traduce cualquier ClubException; solo ReglaNegocioException agrega la regla. */
    public static ProblemDetail desde(ClubException excepcion, String instancia) {
        if (excepcion instanceof ReglaNegocioException regla) {
            return reglaNegocio(regla.getRegla(), regla.getCodigo(), regla.getMessage(), instancia);
        }
        return crear(excepcion.getEstado(), excepcion.getCodigo(), excepcion.getMessage(), instancia);
    }

    /** type y title según el estado (decisión 0002). */
    private enum Categoria {
        VALIDACION("validacion", "Datos de entrada inválidos"),
        NO_AUTENTICADO("no-autenticado", "No autenticado"),
        PROHIBIDO("prohibido", "Acceso prohibido"),
        NO_ENCONTRADO("no-encontrado", "Recurso no encontrado"),
        METODO_NO_PERMITIDO("metodo-no-permitido", "Método no permitido"),
        CONFLICTO("conflicto", "Conflicto con el estado actual"),
        TIPO_NO_SOPORTADO("tipo-no-soportado", "Tipo de contenido no soportado"),
        REGLA_NEGOCIO("regla-negocio", "Regla de negocio violada"),
        SOLICITUD_NO_SOPORTADA("solicitud-no-soportada", "Solicitud no soportada"),
        SERVICIO_NO_DISPONIBLE("servicio-no-disponible", "Servicio no disponible"),
        ERROR_INTERNO("error-interno", "Error interno");

        private final String tipo;
        private final String titulo;

        Categoria(String tipo, String titulo) {
            this.tipo = tipo;
            this.titulo = titulo;
        }

        static Categoria de(HttpStatusCode estado) {
            return switch (estado.value()) {
                case 400 -> VALIDACION;
                case 401 -> NO_AUTENTICADO;
                case 403 -> PROHIBIDO;
                case 404 -> NO_ENCONTRADO;
                case 405 -> METODO_NO_PERMITIDO;
                case 409 -> CONFLICTO;
                case 415 -> TIPO_NO_SOPORTADO;
                case 422 -> REGLA_NEGOCIO;
                case 503 -> SERVICIO_NO_DISPONIBLE;
                default -> estado.is4xxClientError() ? SOLICITUD_NO_SOPORTADA : ERROR_INTERNO;
            };
        }
    }
}
