package site.clikplus.App_AgroRuta.tracking.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Posicion reportada durante un transporte (TrackingPoint del contrato). No es un evento de trazabilidad y no
 * modifica lotes, cantidades ni acuerdos. {@code capturedAt} = instante en el dispositivo; {@code receivedAt} =
 * instante de recepcion en el servidor (puede ser muy posterior si el envio fue offline).
 */
@Entity
@Table(name = "tracking_points")
public class TrackingPoint {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "transport_operation_id", nullable = false)
    private UUID transportOperationId;

    @Column(name = "client_point_id")
    private UUID clientPointId;

    @Column(name = "captured_at", nullable = false)
    private Instant capturedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "latitude", nullable = false)
    private double latitude;

    @Column(name = "longitude", nullable = false)
    private double longitude;

    @Column(name = "gps_accuracy_meters")
    private Double gpsAccuracyMeters;

    /** Velocidad en m/s, tal como la entregan los sistemas moviles. */
    @Column(name = "speed")
    private Double speed;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private TrackingSource source;

    @Column(name = "device_reference", length = 100)
    private String deviceReference;

    protected TrackingPoint() {
        // JPA
    }

    public TrackingPoint(UUID transportOperationId, UUID clientPointId, Instant capturedAt, Instant receivedAt,
            double latitude, double longitude, Double gpsAccuracyMeters, Double speed, TrackingSource source,
            String deviceReference) {
        this.transportOperationId = transportOperationId;
        this.clientPointId = clientPointId;
        this.capturedAt = capturedAt;
        this.receivedAt = receivedAt;
        this.latitude = latitude;
        this.longitude = longitude;
        this.gpsAccuracyMeters = gpsAccuracyMeters;
        this.speed = speed;
        this.source = source;
        this.deviceReference = deviceReference;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransportOperationId() {
        return transportOperationId;
    }

    public UUID getClientPointId() {
        return clientPointId;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public Double getGpsAccuracyMeters() {
        return gpsAccuracyMeters;
    }

    public Double getSpeed() {
        return speed;
    }

    public TrackingSource getSource() {
        return source;
    }

    public String getDeviceReference() {
        return deviceReference;
    }
}
