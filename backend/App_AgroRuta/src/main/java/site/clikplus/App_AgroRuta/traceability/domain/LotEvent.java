package site.clikplus.App_AgroRuta.traceability.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Persistable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/**
 * Evento de trazabilidad de un lote. Inmutable una vez registrado (no hay setters ni endpoint de edicion):
 * las correcciones se registran como un evento CORRECTION_RECORDED que referencia al evento corregido.
 * <p>
 * {@code occurredAt} es cuando ocurrio el hecho; {@code recordedAt} es cuando el servidor lo registro.
 */
@Entity
@Table(name = "lot_events")
public class LotEvent implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "lot_id", nullable = false)
    private UUID lotId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 40)
    private LotEventType eventType;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20)
    private LotEventSource source;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    @Column(name = "description", nullable = false, length = 500)
    private String description;

    @Column(name = "location_description", length = 255)
    private String locationDescription;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "from_location_description", length = 255)
    private String fromLocationDescription;

    @Column(name = "from_latitude")
    private Double fromLatitude;

    @Column(name = "from_longitude")
    private Double fromLongitude;

    @Column(name = "to_location_description", length = 255)
    private String toLocationDescription;

    @Column(name = "to_latitude")
    private Double toLatitude;

    @Column(name = "to_longitude")
    private Double toLongitude;

    @Column(name = "quantity", precision = 14, scale = 3)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "unit", length = 10)
    private LotUnit unit;

    /** Nombre del actor que registra, cuando esta disponible. Dato operativo: no se expone publicamente. */
    @Column(name = "actor_name", length = 150)
    private String actorName;

    /** Si el evento puede mostrarse en la ficha publica del QR. */
    @Column(name = "public_visible", nullable = false)
    private boolean publicVisible;

    /** Lote relacionado (p. ej. padre o sublote en una division). */
    @Column(name = "related_lot_id")
    private UUID relatedLotId;

    /** Evento relacionado (p. ej. evento corregido, o evento SUBDIVIDED que origino el sublote). */
    @Column(name = "related_event_id")
    private UUID relatedEventId;

    /** Operacion comercial/logistica relacionada; se usara en sprints de marketplace/logistica. */
    @Column(name = "related_operation_id")
    private UUID relatedOperationId;

    @Transient
    private boolean newEntity = true;

    protected LotEvent() {
        // JPA
    }

    private LotEvent(UUID lotId, LotEventType eventType, LotEventSource source, Instant occurredAt,
            Instant recordedAt, String description, boolean publicVisible, String actorName) {
        this.id = UUID.randomUUID();
        this.lotId = lotId;
        this.eventType = eventType;
        this.source = source;
        this.occurredAt = occurredAt;
        this.recordedAt = recordedAt;
        this.description = description;
        this.publicVisible = publicVisible;
        this.actorName = actorName;
    }

    /** Evento generado por el backend; {@code actorName} es quien origino la operacion, si se conoce. */
    public static LotEvent system(UUID lotId, LotEventType type, Instant at, String description, String actorName) {
        return new LotEvent(lotId, type, LotEventSource.SYSTEM, at, at, description, true, actorName);
    }

    /** Evento registrado por un usuario operativo. */
    public static LotEvent user(UUID lotId, LotEventType type, Instant occurredAt, Instant recordedAt,
            String description, boolean publicVisible, String actorName) {
        return new LotEvent(lotId, type, LotEventSource.USER, occurredAt, recordedAt, description, publicVisible,
                actorName);
    }

    public LotEvent withLocation(EventLocation location) {
        if (location != null) {
            this.locationDescription = location.description();
            this.latitude = location.latitude();
            this.longitude = location.longitude();
        }
        return this;
    }

    public LotEvent withMovement(EventLocation from, EventLocation to) {
        this.fromLocationDescription = from.description();
        this.fromLatitude = from.latitude();
        this.fromLongitude = from.longitude();
        this.toLocationDescription = to.description();
        this.toLatitude = to.latitude();
        this.toLongitude = to.longitude();
        return this;
    }

    public LotEvent withQuantity(BigDecimal quantity, LotUnit unit) {
        this.quantity = quantity;
        this.unit = unit;
        return this;
    }

    public LotEvent withRelatedLot(UUID relatedLotId) {
        this.relatedLotId = relatedLotId;
        return this;
    }

    public LotEvent withRelatedEvent(UUID relatedEventId) {
        this.relatedEventId = relatedEventId;
        return this;
    }

    /** (Sprint 3) Operacion comercial/logistica relacionada (p. ej. id del acuerdo comercial). */
    public LotEvent withRelatedOperation(UUID relatedOperationId) {
        this.relatedOperationId = relatedOperationId;
        return this;
    }

    /** Excluye el evento de la ficha publica (p. ej. eventos comerciales). */
    public LotEvent asPrivate() {
        this.publicVisible = false;
        return this;
    }

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getLotId() {
        return lotId;
    }

    public LotEventType getEventType() {
        return eventType;
    }

    public LotEventSource getSource() {
        return source;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public String getDescription() {
        return description;
    }

    public EventLocation getLocation() {
        return locationDescription == null ? null : new EventLocation(locationDescription, latitude, longitude);
    }

    public EventLocation getFromLocation() {
        return fromLocationDescription == null ? null
                : new EventLocation(fromLocationDescription, fromLatitude, fromLongitude);
    }

    public EventLocation getToLocation() {
        return toLocationDescription == null ? null : new EventLocation(toLocationDescription, toLatitude, toLongitude);
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LotUnit getUnit() {
        return unit;
    }

    public String getActorName() {
        return actorName;
    }

    public boolean isPublicVisible() {
        return publicVisible;
    }

    public UUID getRelatedLotId() {
        return relatedLotId;
    }

    public UUID getRelatedEventId() {
        return relatedEventId;
    }

    public UUID getRelatedOperationId() {
        return relatedOperationId;
    }
}
