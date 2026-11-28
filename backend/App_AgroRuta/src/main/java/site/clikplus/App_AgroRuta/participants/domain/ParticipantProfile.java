package site.clikplus.App_AgroRuta.participants.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/**
 * Datos privados de contacto y del rol de un participante (ADR-044). Solo los lee y edita el propio participante;
 * no forman parte de {@code ParticipantResponse} ni de la ficha publica. El correo es el usuario de la cuenta y
 * no se edita aqui.
 */
@Entity
@Table(name = "participant_profiles")
public class ParticipantProfile {

    private static final String LIST_SEPARATOR = ";";

    /** Datos editables del perfil. */
    public record Data(DocumentType documentType, String documentNumber, String phone, String locationDescription,
            Double latitude, Double longitude, String operationZone, String businessType, List<String> mainProducts,
            String vehicleType, BigDecimal vehicleCapacity, LotUnit vehicleCapacityUnit, String vehicleDetails,
            String commercialInfo, boolean showOnMap) {
    }

    @Id
    @Column(name = "participant_id")
    private UUID participantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "registration_role", nullable = false, length = 20)
    private RegistrationRole registrationRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, length = 10)
    private DocumentType documentType;

    @Column(name = "document_number", nullable = false, length = 20)
    private String documentNumber;

    @Column(name = "phone", nullable = false, length = 20)
    private String phone;

    @Column(name = "email", nullable = false, length = 120)
    private String email;

    @Column(name = "location_description", nullable = false, length = 255)
    private String locationDescription;

    @Column(name = "latitude")
    private Double latitude;

    @Column(name = "longitude")
    private Double longitude;

    @Column(name = "operation_zone", length = 255)
    private String operationZone;

    @Column(name = "business_type", length = 100)
    private String businessType;

    @Column(name = "main_products", length = 500)
    private String mainProducts;

    @Column(name = "vehicle_type", length = 50)
    private String vehicleType;

    @Column(name = "vehicle_capacity", precision = 14, scale = 3)
    private BigDecimal vehicleCapacity;

    @Enumerated(EnumType.STRING)
    @Column(name = "vehicle_capacity_unit", length = 10)
    private LotUnit vehicleCapacityUnit;

    @Column(name = "vehicle_details", length = 255)
    private String vehicleDetails;

    @Column(name = "commercial_info", length = 500)
    private String commercialInfo;

    /** Consentimiento para aparecer en el mapa del mercado (ADR-047). */
    @Column(name = "show_on_map", nullable = false)
    private boolean showOnMap;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ParticipantProfile() {
        // JPA
    }

    public ParticipantProfile(UUID participantId, RegistrationRole role, String email, Data data, Instant now) {
        this.participantId = participantId;
        this.registrationRole = role;
        this.email = email;
        this.createdAt = now;
        apply(data, now);
    }

    public final void apply(Data d, Instant now) {
        this.documentType = d.documentType();
        this.documentNumber = d.documentNumber();
        this.phone = d.phone();
        this.locationDescription = d.locationDescription();
        this.latitude = d.latitude();
        this.longitude = d.longitude();
        this.operationZone = d.operationZone();
        this.businessType = d.businessType();
        this.mainProducts = d.mainProducts() == null || d.mainProducts().isEmpty() ? null
                : String.join(LIST_SEPARATOR, d.mainProducts());
        this.vehicleType = d.vehicleType();
        this.vehicleCapacity = d.vehicleCapacity();
        this.vehicleCapacityUnit = d.vehicleCapacityUnit();
        this.vehicleDetails = d.vehicleDetails();
        this.commercialInfo = d.commercialInfo();
        this.showOnMap = d.showOnMap();
        this.updatedAt = now;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public RegistrationRole getRegistrationRole() {
        return registrationRole;
    }

    public DocumentType getDocumentType() {
        return documentType;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public String getLocationDescription() {
        return locationDescription;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getOperationZone() {
        return operationZone;
    }

    public String getBusinessType() {
        return businessType;
    }

    public List<String> getMainProducts() {
        return mainProducts == null ? List.of() : Arrays.stream(mainProducts.split(LIST_SEPARATOR)).toList();
    }

    public String getVehicleType() {
        return vehicleType;
    }

    public BigDecimal getVehicleCapacity() {
        return vehicleCapacity;
    }

    public LotUnit getVehicleCapacityUnit() {
        return vehicleCapacityUnit;
    }

    public String getVehicleDetails() {
        return vehicleDetails;
    }

    public String getCommercialInfo() {
        return commercialInfo;
    }

    public boolean isShowOnMap() {
        return showOnMap;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
