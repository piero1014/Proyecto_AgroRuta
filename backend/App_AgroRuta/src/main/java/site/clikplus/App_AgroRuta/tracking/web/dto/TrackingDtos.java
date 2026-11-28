package site.clikplus.App_AgroRuta.tracking.web.dto;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.tracking.domain.TrackingPoint;
import site.clikplus.App_AgroRuta.tracking.domain.TrackingSource;

/** DTO de seguimiento GPS (contracts/domain-contracts.md §6.2). */
public final class TrackingDtos {

    private TrackingDtos() {
    }

    /**
     * Punto reportado. Se valida individualmente en el servicio (un punto invalido no bloquea a los demas).
     * {@code clientPointId}: UUID generado en el dispositivo, recomendado para reenvios offline idempotentes.
     */
    public record TrackingPointRequest(
            UUID clientPointId,
            Double latitude,
            Double longitude,
            OffsetDateTime capturedAt,
            Double gpsAccuracyMeters,
            Double speed,
            TrackingSource source,
            String deviceReference) {
    }

    /** POST /api/v1/transport-operations/{id}/tracking-points: 1 a 500 puntos, en cualquier orden. */
    public record TrackingBatchRequest(@NotNull @Size(min = 1, max = 500) List<TrackingPointRequest> points) {
    }

    public record TrackingPointResponse(
            UUID id,
            UUID transportOperationId,
            UUID clientPointId,
            double latitude,
            double longitude,
            Instant capturedAt,
            Instant receivedAt,
            Double gpsAccuracyMeters,
            Double speed,
            TrackingSource source,
            String deviceReference) {

        public static TrackingPointResponse of(TrackingPoint p) {
            return new TrackingPointResponse(p.getId(), p.getTransportOperationId(), p.getClientPointId(),
                    p.getLatitude(), p.getLongitude(), p.getCapturedAt(), p.getReceivedAt(), p.getGpsAccuracyMeters(),
                    p.getSpeed(), p.getSource(), p.getDeviceReference());
        }
    }
}
