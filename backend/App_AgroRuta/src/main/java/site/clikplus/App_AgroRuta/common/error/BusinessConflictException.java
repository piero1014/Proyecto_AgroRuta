package site.clikplus.App_AgroRuta.common.error;

import java.util.List;

/**
 * La solicitud es valida en forma, pero el estado actual del recurso impide ejecutarla
 * (p. ej. cantidad disponible insuficiente). Se traduce a HTTP 409 con un codigo especifico.
 */
public class BusinessConflictException extends RuntimeException {

    private final String code;
    private final List<ApiError.FieldErrorDetail> details;

    public BusinessConflictException(String code, String message, List<ApiError.FieldErrorDetail> details) {
        super(message);
        this.code = code;
        this.details = List.copyOf(details);
    }

    public String getCode() {
        return code;
    }

    public List<ApiError.FieldErrorDetail> getDetails() {
        return details;
    }
}
