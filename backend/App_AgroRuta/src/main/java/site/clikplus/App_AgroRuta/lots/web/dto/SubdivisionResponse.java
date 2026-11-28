package site.clikplus.App_AgroRuta.lots.web.dto;

import java.util.List;
import java.util.UUID;

/**
 * Resultado de una division.
 *
 * @param subdivisionEventId id del evento SUBDIVIDED registrado en el lote padre
 * @param parentLot          lote padre con su cantidad disponible actualizada
 * @param subLots            sublotes creados, cada uno con su propio codigo y URL publica (QR)
 */
public record SubdivisionResponse(UUID subdivisionEventId, LotResponse parentLot, List<LotResponse> subLots) {
}
