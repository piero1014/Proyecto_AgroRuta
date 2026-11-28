package site.clikplus.App_AgroRuta.lots.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;

/** Ubicacion. Latitud y longitud son opcionales, pero deben enviarse juntas. */
public record LocationRequest(
        @NotBlank @Size(max = 255) String description,
        @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
        @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude) {

    /** true si solo se envio una de las dos coordenadas. */
    public boolean hasIncompleteCoordinates() {
        return (latitude == null) != (longitude == null);
    }

    public EventLocation toEventLocation() {
        return new EventLocation(description.trim(), latitude, longitude);
    }
}
