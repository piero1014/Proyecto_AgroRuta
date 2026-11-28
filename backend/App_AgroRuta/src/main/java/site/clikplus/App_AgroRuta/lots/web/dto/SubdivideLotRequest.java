package site.clikplus.App_AgroRuta.lots.web.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import site.clikplus.App_AgroRuta.lots.domain.LotUnit;

/**
 * Cuerpo de POST /api/v1/lots/{id}/subdivisions. Entre 2 y 50 partes; cada parte indica su cantidad y la
 * unidad, que debe coincidir con la del lote padre (no se convierten unidades).
 */
public record SubdivideLotRequest(
        @NotNull @Size(min = 2, max = 50) List<@NotNull @Valid Part> parts,
        @Size(max = 150) String actorName) {

    public record Part(
            @NotNull @Positive @Digits(integer = 11, fraction = 3) BigDecimal quantity,
            @NotNull LotUnit unit) {
    }
}
