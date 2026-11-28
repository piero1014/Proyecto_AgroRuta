package site.clikplus.App_AgroRuta.environment.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalObservation;
import site.clikplus.App_AgroRuta.environment.domain.EnvironmentalVariable;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementScope;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementSource;
import site.clikplus.App_AgroRuta.environment.domain.MeasurementUnit;

/** DTO de observaciones ambientales (contracts/domain-contracts.md §6.3). */
public final class EnvironmentDtos {

    private EnvironmentDtos() {
    }

    /** Se valida individualmente en el servicio. */
    public record ObservationRequest(
            UUID clientObservationId,
            EnvironmentalVariable variable,
            BigDecimal value,
            MeasurementUnit unit,
            MeasurementScope scope,
            MeasurementSource sourceType,
            String sensorReference,
            String provider,
            OffsetDateTime capturedAt,
            Double latitude,
            Double longitude) {
    }

    /** POST /api/v1/transport-operations/{id}/environmental-observations: 1 a 500 observaciones. */
    public record ObservationBatchRequest(@NotNull @Size(min = 1, max = 500) List<ObservationRequest> observations) {
    }

    /**
     * @param measured       true = dato medido (sensor fisico o lectura manual); false = estimacion meteorologica
     * @param interpretation texto para mostrar junto al valor; nunca lo presenta como temperatura del producto
     */
    public record ObservationResponse(
            UUID id,
            UUID transportOperationId,
            UUID clientObservationId,
            EnvironmentalVariable variable,
            BigDecimal value,
            MeasurementUnit unit,
            MeasurementScope scope,
            MeasurementSource sourceType,
            boolean measured,
            String sensorReference,
            String provider,
            Instant capturedAt,
            Instant receivedAt,
            Double latitude,
            Double longitude,
            String interpretation) {

        public static ObservationResponse of(EnvironmentalObservation o) {
            return new ObservationResponse(o.getId(), o.getTransportOperationId(), o.getClientObservationId(),
                    o.getVariable(), o.getValue().stripTrailingZeros().scale() < 0 ? o.getValue().setScale(0)
                            : o.getValue().stripTrailingZeros(),
                    o.getUnit(), o.getScope(), o.getSourceType(), o.isMeasured(), o.getSensorReference(),
                    o.getProvider(), o.getCapturedAt(), o.getReceivedAt(), o.getLatitude(), o.getLongitude(),
                    interpretation(o));
        }

        private static String interpretation(EnvironmentalObservation o) {
            String what = switch (o.getScope()) {
                case OUTDOOR_AMBIENT -> "ambiente exterior";
                case CARGO_COMPARTMENT -> "aire del compartimento de carga";
            };
            String how = switch (o.getSourceType()) {
                case PHYSICAL_SENSOR -> "medido por sensor " + o.getSensorReference();
                case MANUAL_READING -> "lectura manual";
                case WEATHER_ESTIMATE -> "estimacion meteorologica (" + o.getProvider() + ")";
            };
            return "Dato de " + what + ", " + how + ". No representa la temperatura interna del producto.";
        }
    }
}
