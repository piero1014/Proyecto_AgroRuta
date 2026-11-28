package site.clikplus.App_AgroRuta.common.error;

import java.util.List;

/** Violacion de una regla de negocio o validacion cruzada. Se traduce a HTTP 400 VALIDATION_ERROR. */
public class BusinessValidationException extends RuntimeException {

    private final List<ApiError.FieldErrorDetail> details;

    public BusinessValidationException(String message, List<ApiError.FieldErrorDetail> details) {
        super(message);
        this.details = List.copyOf(details);
    }

    public BusinessValidationException(String field, String message) {
        this(message, List.of(new ApiError.FieldErrorDetail(field, message)));
    }

    public List<ApiError.FieldErrorDetail> getDetails() {
        return details;
    }
}
