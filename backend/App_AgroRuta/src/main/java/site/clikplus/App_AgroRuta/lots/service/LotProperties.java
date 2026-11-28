package site.clikplus.App_AgroRuta.lots.service;

import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracion del codigo legible de lotes.
 *
 * @param codePrefix prefijo del codigo (LOT_CODE_PREFIX), por defecto LOT
 * @param codeZone   zona horaria para el anio del codigo (LOT_CODE_ZONE), por defecto America/Lima
 */
@ConfigurationProperties(prefix = "agroruta.lots")
public record LotProperties(String codePrefix, ZoneId codeZone) {

    public LotProperties {
        if (codePrefix == null || codePrefix.isBlank()) {
            codePrefix = "LOT";
        }
        if (codeZone == null) {
            codeZone = ZoneId.of("America/Lima");
        }
    }
}
