package site.clikplus.App_AgroRuta.common.error;

import java.time.Instant;
import java.util.List;

/** Estructura de error comun definida en contracts/api-conventions.md. */
public record ApiError(
        Instant timestamp,
        int status,
        String code,
        String message,
        List<FieldErrorDetail> details,
        String path) {

    public record FieldErrorDetail(String field, String message) {
    }
}
