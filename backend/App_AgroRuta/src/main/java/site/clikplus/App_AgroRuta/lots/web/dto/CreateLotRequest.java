package site.clikplus.App_AgroRuta.lots.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/**
 * Cuerpo de POST /api/v1/lots (ver contracts/domain-contracts.md, seccion CreateLotRequest).
 * Regla adicional validada en servicio: al menos una de productionDate/harvestDate.
 */
public record CreateLotRequest(
        @NotBlank @Size(max = 50)
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "debe ser un codigo en mayusculas, p. ej. AVOCADO")
        String productType,

        @Size(max = 50)
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "debe ser un codigo en mayusculas, p. ej. HASS")
        String variety,

        @NotNull @Positive @Digits(integer = 11, fraction = 3)
        BigDecimal quantity,

        @NotNull
        LotUnit unit,

        @NotNull @Valid
        LocationRequest productionLocation,

        @NotBlank @Size(max = 150)
        String producerName,

        @PastOrPresent
        LocalDate productionDate,

        @PastOrPresent
        LocalDate harvestDate) {
}
