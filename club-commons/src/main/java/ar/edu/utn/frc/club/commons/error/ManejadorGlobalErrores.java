package ar.edu.utn.frc.club.commons.error;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import ar.edu.utn.frc.club.commons.tiempo.FranjaHorariaInvalidaException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;

/**
 * Traduce toda excepción que sale de un controller al ProblemDetail del Anexo A.4 (decisión 0002).
 * Llega a cada servicio por ErroresAutoConfiguration. Tiene la menor prioridad: si un servicio
 * declara su propio @RestControllerAdvice, el del servicio se consulta primero.
 * Los errores propios de Spring MVC (JSON mal formado, 404 de ruta, 405, 415...) los resuelve
 * ResponseEntityExceptionHandler y pasan todos por handleExceptionInternal, donde se les pone codigo.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class ManejadorGlobalErrores extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManejadorGlobalErrores.class);

    static final String DETALLE_VALIDACION = "Hay datos inválidos en el pedido";
    static final String DETALLE_CUERPO_ILEGIBLE = "El cuerpo del pedido no se puede leer";
    static final String MENSAJE_PARAMETRO_FALTANTE = "Es obligatorio";
    static final String MENSAJE_TIPO_INCORRECTO = "No tiene el tipo esperado";
    static final String DETALLE_PROHIBIDO = "No tiene permiso para realizar esta operación";
    static final String DETALLE_INTERNO = "Ocurrió un error inesperado";

    @ExceptionHandler(ClubException.class)
    public ResponseEntity<ProblemDetail> manejarClub(ClubException ex, HttpServletRequest pedido) {
        if (ex instanceof ServicioNoDisponibleException) {
            log.warn("503 en {}: {}", pedido.getRequestURI(), ex.getMessage(), ex.getCause());
        }
        return responder(Problemas.desde(ex, pedido.getRequestURI()));
    }

    @ExceptionHandler(FranjaHorariaInvalidaException.class)
    public ResponseEntity<ProblemDetail> manejarFranja(FranjaHorariaInvalidaException ex, HttpServletRequest pedido) {
        return responder(Problemas.validacion(ex.getMessage(), List.of(), pedido.getRequestURI()));
    }

    /** @Validated en una clase: las restricciones de los parámetros se informan por campo. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> manejarRestricciones(ConstraintViolationException ex,
                                                              HttpServletRequest pedido) {
        List<ErrorCampo> errores = ex.getConstraintViolations().stream()
                .map(v -> new ErrorCampo(ultimoNodo(v.getPropertyPath()), v.getMessage()))
                .toList();
        return responder(Problemas.validacion(DETALLE_VALIDACION, errores, pedido.getRequestURI()));
    }

    /**
     * @PreAuthorize rechaza dentro de la invocación del controller, así que la excepción pasa por acá
     * antes que por el AccessDeniedHandler de seguridad/. Sin este método la atraparía el de Exception (500).
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> manejarAccesoDenegado(AccessDeniedException ex, HttpServletRequest pedido) {
        return responder(Problemas.crear(HttpStatus.FORBIDDEN, CodigosError.PROHIBIDO,
                DETALLE_PROHIBIDO, pedido.getRequestURI()));
    }

    /** Error inesperado: el detalle completo va solo al log, nunca a la respuesta. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejarInesperado(Exception ex, HttpServletRequest pedido) {
        log.error("500 en {} {}", pedido.getMethod(), pedido.getRequestURI(), ex);
        return responder(Problemas.crear(HttpStatus.INTERNAL_SERVER_ERROR, CodigosError.ERROR_INTERNO,
                DETALLE_INTERNO, pedido.getRequestURI()));
    }

    /** @Valid @RequestBody: un error por campo del cuerpo. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = new ArrayList<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errores.add(new ErrorCampo(e.getField(), e.getDefaultMessage())));
        ex.getBindingResult().getGlobalErrors()
                .forEach(e -> errores.add(new ErrorCampo(e.getObjectName(), e.getDefaultMessage())));
        return handleExceptionInternal(ex, Problemas.validacion(DETALLE_VALIDACION, errores, ruta(request)),
                headers, status, request);
    }

    /** Restricciones en @PathVariable o @RequestParam (validación de métodos de Spring 6.1). */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ErrorCampo> errores = new ArrayList<>();
        ex.getParameterValidationResults().forEach(resultado -> {
            if (resultado instanceof ParameterErrors erroresDeObjeto) {
                erroresDeObjeto.getFieldErrors()
                        .forEach(e -> errores.add(new ErrorCampo(e.getField(), e.getDefaultMessage())));
            } else {
                String parametro = resultado.getMethodParameter().getParameterName();
                resultado.getResolvableErrors()
                        .forEach(e -> errores.add(new ErrorCampo(parametro, e.getDefaultMessage())));
            }
        });
        return handleExceptionInternal(ex, Problemas.validacion(DETALLE_VALIDACION, errores, ruta(request)),
                headers, status, request);
    }

    /**
     * Por acá pasan todas las respuestas de ResponseEntityExceptionHandler. Si el cuerpo todavía no es
     * un ProblemDetail de commons (no tiene codigo), se arma uno con el codigo genérico del estado.
     * Un 400 siempre sale con errores (A.4), vacío si no hay un campo que nombrar, y con el detail en
     * español (decisión 0022): el de Spring está en inglés.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body,
            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (!esDeCommons(body) && statusCode.value() == HttpStatus.BAD_REQUEST.value()) {
            body = Problemas.validacion(detalleDe400(ex), erroresDe400(ex), ruta(request));
        } else if (!esDeCommons(body)) {
            String detalle = statusCode.is5xxServerError() ? DETALLE_INTERNO : detalleDe(body, ex);
            if (statusCode.is5xxServerError()) {
                log.error("{} en {}", statusCode.value(), ruta(request), ex);
            }
            body = Problemas.crear(statusCode, codigoGenerico(statusCode), detalle, ruta(request));
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    static String codigoGenerico(HttpStatusCode estado) {
        return switch (estado.value()) {
            case 400 -> CodigosError.VALIDACION;
            case 404 -> CodigosError.RUTA_NO_ENCONTRADA;
            case 405 -> CodigosError.METODO_NO_PERMITIDO;
            case 415 -> CodigosError.TIPO_NO_SOPORTADO;
            default -> estado.is4xxClientError() ? CodigosError.SOLICITUD_NO_SOPORTADA : CodigosError.ERROR_INTERNO;
        };
    }

    private static boolean esDeCommons(@Nullable Object body) {
        return body instanceof ProblemDetail problema
                && problema.getProperties() != null
                && problema.getProperties().containsKey("codigo");
    }

    private static String detalleDe400(Exception ex) {
        return ex instanceof HttpMessageNotReadableException ? DETALLE_CUERPO_ILEGIBLE : DETALLE_VALIDACION;
    }

    /** Solo el parámetro faltante y el de tipo incorrecto nombran un campo; el resto va con la lista vacía. */
    private static List<ErrorCampo> erroresDe400(Exception ex) {
        if (ex instanceof MissingServletRequestParameterException faltante) {
            return List.of(new ErrorCampo(faltante.getParameterName(), MENSAJE_PARAMETRO_FALTANTE));
        }
        if (ex instanceof TypeMismatchException tipo && tipo.getPropertyName() != null) {
            return List.of(new ErrorCampo(tipo.getPropertyName(), MENSAJE_TIPO_INCORRECTO));
        }
        return List.of();
    }

    private static String detalleDe(@Nullable Object body, Exception ex) {
        if (body instanceof ProblemDetail problema && problema.getDetail() != null) {
            return problema.getDetail();
        }
        return ex.getMessage();
    }

    private static String ultimoNodo(Path camino) {
        String nombre = null;
        for (Path.Node nodo : camino) {
            nombre = nodo.getName();
        }
        return nombre != null ? nombre : camino.toString();
    }

    private static String ruta(WebRequest request) {
        if (request instanceof ServletWebRequest servlet) {
            return servlet.getRequest().getRequestURI();
        }
        return null;
    }

    private static ResponseEntity<ProblemDetail> responder(ProblemDetail problema) {
        return ResponseEntity.status(problema.getStatus()).body(problema);
    }
}
