package site.clikplus.App_AgroRuta.environment.domain;

import java.math.BigDecimal;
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

/** Observacion ambiental durante un transporte, con fuente, ambito y fechas de captura y recepcion. */
@Entity
@Table(name = "environmental_observations")
public class EnvironmentalObservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "transport_operation_id", nullable = false)
    private UUID transportOperationId;

    @Column(name = "client_observation_id")
    private UUID clientObservationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "variable", nullable = false, length = 30)
    private EnvironmentalVariable variable;

    @Column(name = "observed_value", nullable = false, precision = 8, scale = 2)
    private BigDecimal value;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", nullable = false, length = 10)
    private MeasurementUnit unit;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 30)
    private MeasurementScope scope;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 30)
    private MeasurementSource sourceType;

    @Column(name = "sensor_reference", length = 100)
    private String sensorReference;

    @Column(name = "provider", length = 100)
    private String provider;

    @Column(name = "captured_at", nullable = false)
    private Instant capturedAt;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    protected EnvironmentalObservation() {
        // JPA
    }

    public EnvironmentalObservation(UUID transportOperationId, UUID clientObservationId, EnvironmentalVariable variable,
            BigDecimal value, MeasurementScope scope, MeasurementSource sourceType, String sensorReference,
            String provider, Instant capturedAt, Instant receivedAt, Double latitude, Double longitude) {
        this.transportOperationId = transportOperationId;
        this.clientObservationId = clientObservationId;
        this.variable = variable;
        this.value = value;
        this.unit = variable.unit();
        this.scope = scope;
        this.sourceType = sourceType;
        this.sensorReference = sensorReference;
        this.provider = provider;
        this.capturedAt = capturedAt;
        this.receivedAt = receivedAt;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** true si es un dato medido (sensor o instrumento); false si es una estimacion meteorologica. */
    public boolean isMeasured() {
        return sourceType != MeasurementSource.WEATHER_ESTIMATE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransportOperationId() {
        return transportOperationId;
    }

    public UUID getClientObservationId() {
        return clientObservationId;
    }

    public EnvironmentalVariable getVariable() {
        return variable;
    }

    public BigDecimal getValue() {
        return value;
    }

    public MeasurementUnit getUnit() {
        return unit;
    }

    public MeasurementScope getScope() {
        return scope;
    }

    public MeasurementSource getSourceType() {
        return sourceType;
    }

    public String getSensorReference() {
        return sensorReference;
    }

    public String getProvider() {
        return provider;
    }

    public Instant getCapturedAt() {
        return capturedAt;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }
}
