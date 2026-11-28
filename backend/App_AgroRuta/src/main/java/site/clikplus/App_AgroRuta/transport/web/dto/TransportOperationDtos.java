package site.clikplus.App_AgroRuta.transport.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.PartyRef;
import site.clikplus.App_AgroRuta.transport.domain.Delivery;
import site.clikplus.App_AgroRuta.transport.domain.ReceptionStatus;
import site.clikplus.App_AgroRuta.transport.domain.TransportOperationStatus;

/** DTO de ejecucion del transporte y entrega (contracts/domain-contracts.md §6.1). */
public final class TransportOperationDtos {

    private TransportOperationDtos() {
    }

    /** POST /api/v1/logistics-agreements/{id}/transport-operations (solo el transportista). */
    public record CreateTransportOperationRequest(
            @NotNull UUID participantId,
            @Min(10) @Max(360) Integer trackingIntervalMinutes,
            OffsetDateTime plannedPickupAt,
            OffsetDateTime plannedDeliveryAt) {
    }

    public record VehicleRequest(
            @NotBlank @Pattern(regexp = "^[A-Z0-9-]{5,10}$", message = "placa en mayusculas, p. ej. ABC-123") String plate,
            @NotBlank @Size(max = 50) @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "codigo en mayusculas, p. ej. REFRIGERATED_TRUCK") String vehicleType,
            @Size(max = 200) String description) {
    }

    /** POST /api/v1/transport-operations/{id}/assign */
    public record AssignVehicleRequest(
            @NotNull UUID participantId,
            @NotNull @Valid VehicleRequest vehicle,
            @Size(max = 150) String driverName) {
    }

    public record CargoLotRequest(
            @NotNull UUID lotId,
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit) {
    }

    /**
     * POST /api/v1/transport-operations/{id}/prepare. {@code lots} reemplaza la carga; si se omite se mantiene la
     * precargada desde el acuerdo comercial vinculado.
     */
    public record PrepareRequest(
            @NotNull UUID participantId,
            @Size(max = 50) List<@NotNull @Valid CargoLotRequest> lots) {
    }

    /** start / arrive / complete. {@code occurredAt} opcional (por defecto, ahora): permite registrar tarde. */
    public record MilestoneRequest(@NotNull UUID participantId, OffsetDateTime occurredAt) {
    }

    public record DeliveredLotRequest(
            @NotNull UUID lotId,
            @NotNull @PositiveOrZero @Digits(integer = 11, fraction = 3) BigDecimal deliveredQuantity) {
    }

    /** POST /api/v1/transport-operations/{id}/delivery */
    public record DeliveryRequest(
            @NotNull UUID receiverParticipantId,
            @NotNull ParticipantCapability actingCapability,
            OffsetDateTime deliveredAt,
            @NotNull ReceptionStatus receptionStatus,
            @NotNull @Size(min = 1, max = 50) List<@NotNull @Valid DeliveredLotRequest> lots,
            @Size(max = 1000) String observations) {
    }

    public record VehicleResponse(String plate, String vehicleType, String description) {
    }

    public record CargoLotResponse(UUID lotId, String lotCode, UUID parentLotId, UUID rootLotId, String rootLotCode,
            boolean subLot, BigDecimal quantity, LotUnit unit) {
    }

    public record TransportOperationResponse(
            UUID id,
            UUID logisticsAgreementId,
            UUID relatedCommercialAgreementId,
            UUID carrierParticipantId,
            UUID shipperParticipantId,
            TransportOperationStatus status,
            List<String> allowedActions,
            String cargoDescription,
            BigDecimal quantity,
            LotUnit unit,
            String origin,
            String destination,
            Instant plannedPickupAt,
            Instant plannedDeliveryAt,
            int trackingIntervalMinutes,
            VehicleResponse vehicle,
            String driverName,
            List<CargoLotResponse> lots,
            Instant assignedAt,
            Instant readyAt,
            Instant startedAt,
            Instant arrivedAt,
            Instant deliveredAt,
            Instant completedAt,
            Instant cancelledAt,
            String cancelReason,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record DeliveryLotResponse(UUID lotId, String lotCode, UUID rootLotId, BigDecimal transportedQuantity,
            BigDecimal deliveredQuantity, BigDecimal rejectedQuantity, LotUnit unit) {
    }

    public record DeliveryResponse(
            UUID id,
            UUID transportOperationId,
            PartyRef receiver,
            Instant deliveredAt,
            Instant recordedAt,
            ReceptionStatus receptionStatus,
            String observations,
            List<DeliveryLotResponse> lots) {

        public static DeliveryResponse of(Delivery d) {
            return new DeliveryResponse(d.getId(), d.getTransportOperationId(),
                    new PartyRef(d.getReceiverParticipantId(), d.getReceiverCapability()), d.getDeliveredAt(),
                    d.getRecordedAt(), d.getReceptionStatus(), d.getObservations(),
                    d.getLots().stream().map(l -> new DeliveryLotResponse(l.getLotId(), l.getLotCode(), l.getRootLotId(),
                            Quantities.normalize(l.getTransportedQuantity()),
                            Quantities.normalize(l.getDeliveredQuantity()),
                            Quantities.normalize(l.getRejectedQuantity()), l.getUnit())).toList());
        }
    }
}
