package site.clikplus.App_AgroRuta.participants.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.DocumentType;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantProfile;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantType;
import site.clikplus.App_AgroRuta.participants.domain.RegistrationRole;

/** Perfil privado del participante (contracts/domain-contracts.md §13, ADR-044). */
public final class ProfileDtos {

    private ProfileDtos() {
    }

    public static final String PHONE_PATTERN = "^\\+?[0-9 ]{7,20}$";

    public record ProfileLocation(
            @NotBlank @Size(max = 255) String description,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude) {
    }

    /** Campos comunes al registro y a la edicion. Las reglas por rol se validan en el servicio. */
    public record ProfileFields(
            @NotNull DocumentType documentType,
            @NotBlank @Size(max = 20) String documentNumber,
            @NotBlank @Pattern(regexp = PHONE_PATTERN, message = "7 a 20 digitos; puede empezar con +") String phone,
            @NotNull @Valid ProfileLocation location,
            @Size(max = 255) String operationZone,
            @Size(max = 100) String businessType,
            @Size(max = 20) List<@NotBlank @Size(max = 50) String> mainProducts,
            @Size(max = 50) String vehicleType,
            @DecimalMin(value = "0", inclusive = false) BigDecimal vehicleCapacity,
            LotUnit vehicleCapacityUnit,
            @Size(max = 255) String vehicleDetails,
            @Size(max = 500) String commercialInfo,
            /** (Sprint 7, ADR-047) Mostrar nombre, zona y ubicacion en el mapa del mercado. Nulo = false. */
            Boolean showOnMap) {

        public ParticipantProfile.Data toData() {
            return new ParticipantProfile.Data(documentType, documentNumber.trim(), phone.trim(),
                    location.description().trim(), location.latitude(), location.longitude(), blankToNull(operationZone),
                    blankToNull(businessType), mainProducts == null ? List.of() : mainProducts.stream().map(String::trim).toList(),
                    blankToNull(vehicleType), vehicleCapacity, vehicleCapacityUnit, blankToNull(vehicleDetails),
                    blankToNull(commercialInfo), Boolean.TRUE.equals(showOnMap));
        }

        private static String blankToNull(String s) {
            return s == null || s.isBlank() ? null : s.trim();
        }
    }

    /**
     * Cuerpo de PUT /api/v1/profile. El rol no se edita. {@code email} solo se usa si el participante aun no tiene
     * perfil (creado por el administrador); en un perfil existente el correo es el usuario y no cambia.
     */
    public record UpdateProfileRequest(
            @NotBlank @Size(max = 150) String displayName,
            @Size(max = 120) @jakarta.validation.constraints.Email String email,
            @NotNull @Valid ProfileFields profile) {
    }

    /**
     * Respuesta de GET/PUT /api/v1/profile. {@code profile} es nulo si el participante fue creado por el
     * administrador y aun no completo sus datos. {@code reputation} no existe todavia en el backend (siempre nulo).
     */
    public record ProfileResponse(
            UUID participantId,
            String displayName,
            ParticipantType participantType,
            List<ParticipantCapability> capabilities,
            String username,
            RegistrationRole registrationRole,
            String email,
            ProfileFields profile,
            BigDecimal reputation,
            Instant updatedAt) {

        public static ProfileResponse of(Participant p, String username, ParticipantProfile pr) {
            ProfileFields fields = pr == null ? null : new ProfileFields(pr.getDocumentType(), pr.getDocumentNumber(),
                    pr.getPhone(), new ProfileLocation(pr.getLocationDescription(), pr.getLatitude(), pr.getLongitude()),
                    pr.getOperationZone(), pr.getBusinessType(), pr.getMainProducts(), pr.getVehicleType(),
                    pr.getVehicleCapacity(), pr.getVehicleCapacityUnit(), pr.getVehicleDetails(), pr.getCommercialInfo(),
                    pr.isShowOnMap());
            return new ProfileResponse(p.getId(), p.getDisplayName(), p.getParticipantType(),
                    p.getCapabilities().stream().sorted().toList(), username,
                    pr == null ? null : pr.getRegistrationRole(), pr == null ? null : pr.getEmail(), fields, null,
                    pr == null ? p.getUpdatedAt() : pr.getUpdatedAt());
        }
    }
}
