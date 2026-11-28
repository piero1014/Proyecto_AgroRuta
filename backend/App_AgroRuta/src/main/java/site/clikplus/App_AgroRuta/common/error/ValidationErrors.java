package site.clikplus.App_AgroRuta.common.error;

import java.util.ArrayList;
import java.util.List;

/** Acumulador de errores de validacion cruzada; lanza BusinessValidationException (400) si hay alguno. */
public final class ValidationErrors {

    private final List<ApiError.FieldErrorDetail> details = new ArrayList<>();

    public ValidationErrors add(String field, String message) {
        details.add(new ApiError.FieldErrorDetail(field, message));
        return this;
    }

    public boolean isEmpty() {
        return details.isEmpty();
    }

    public void throwIfAny() {
        if (!details.isEmpty()) {
            throw new BusinessValidationException("La solicitud contiene datos invalidos", details);
        }
    }
}
