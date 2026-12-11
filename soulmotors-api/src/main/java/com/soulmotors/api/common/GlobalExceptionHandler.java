package com.soulmotors.api.common;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Formato único de error para el frontend: {timestamp, status, error, mensaje, campos}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ApiError(Instant timestamp, int status, String error, String mensaje,
                           Map<String, String> campos) {

        public static ResponseEntity<ApiError> of(HttpStatusCode statusCode, String mensaje, Map<String, String> campos) {
            HttpStatus resolved = HttpStatus.resolve(statusCode.value());
            String reason = resolved != null ? resolved.getReasonPhrase() : "Error";
            return ResponseEntity.status(statusCode)
                    .body(new ApiError(Instant.now(), statusCode.value(), reason, mensaje, campos));
        }
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validacion(MethodArgumentNotValidException ex) {
        Map<String, String> campos = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> campos.putIfAbsent(e.getField(), e.getDefaultMessage()));
        return ApiError.of(HttpStatus.BAD_REQUEST, "Datos inválidos", campos);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> cuerpoInvalido(HttpMessageNotReadableException ex) {
        return ApiError.of(HttpStatus.BAD_REQUEST, "El cuerpo de la petición no es un JSON válido", null);
    }

    @ExceptionHandler(BadCredentialsException.class)
    ResponseEntity<ApiError> credenciales(BadCredentialsException ex) {
        return ApiError.of(HttpStatus.UNAUTHORIZED, ex.getMessage(), null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<ApiError> sinPermiso(AccessDeniedException ex) {
        return ApiError.of(HttpStatus.FORBIDDEN, "Su rol no tiene permiso para esta acción", null);
    }

    @ExceptionHandler(NoEncontradoException.class)
    ResponseEntity<ApiError> noEncontrado(NoEncontradoException ex) {
        return ApiError.of(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(NotFoundException.class)
    ResponseEntity<ApiError> notFound(NotFoundException ex) {
        return ApiError.of(HttpStatus.NOT_FOUND, ex.getMessage(), null);
    }

    @ExceptionHandler(ConflictoException.class)
    ResponseEntity<ApiError> conflicto(ConflictoException ex) {
        return ApiError.of(HttpStatus.CONFLICT, ex.getMessage(), ex.getCampos());
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ApiError> conflict(ConflictException ex) {
        return ApiError.of(HttpStatus.CONFLICT, ex.getMessage(), null);
    }

    @ExceptionHandler(BusinessException.class)
    ResponseEntity<ApiError> business(BusinessException ex) {
        return ApiError.of(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    /** Respaldo si dos peticiones simultáneas chocan con un UNIQUE o FK de la BD. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integridad(DataIntegrityViolationException ex) {
        return ApiError.of(HttpStatus.CONFLICT,
                "La operación entra en conflicto con datos existentes (registro duplicado o en uso)", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ApiError> parametroInvalido(MethodArgumentTypeMismatchException ex) {
        return ApiError.of(HttpStatus.BAD_REQUEST, "Parámetro inválido: " + ex.getName(), null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ApiError> argumentoInvalido(IllegalArgumentException ex) {
        return ApiError.of(HttpStatus.BAD_REQUEST, ex.getMessage(), null);
    }

    /** Conserva el estado HTTP (400, 404, 405, 415, etc.) de las excepciones estándar de Spring MVC. */
    @ExceptionHandler(ErrorResponseException.class)
    ResponseEntity<ApiError> errorSpringMvc(ErrorResponseException ex) {
        String detalle = ex.getBody().getDetail();
        String mensaje = (detalle != null && !detalle.isBlank()) ? detalle : ex.getMessage();
        return ApiError.of(ex.getStatusCode(), mensaje, null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> errorInterno(Exception ex) {
        if (ex instanceof ErrorResponse errorResponse) {
            String detalle = errorResponse.getBody().getDetail();
            String mensaje = (detalle != null && !detalle.isBlank()) ? detalle : ex.getMessage();
            return ApiError.of(errorResponse.getStatusCode(), mensaje, null);
        }
        log.error("Error inesperado no controlado en API", ex);
        return ApiError.of(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor", null);
    }
}
