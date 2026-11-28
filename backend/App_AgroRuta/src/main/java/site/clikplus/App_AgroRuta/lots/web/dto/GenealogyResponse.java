package site.clikplus.App_AgroRuta.lots.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import site.clikplus.App_AgroRuta.lots.domain.LotUnit;
import site.clikplus.App_AgroRuta.traceability.web.dto.LotEventResponse;

/**
 * Respuesta de GET /api/v1/lots/{id}/genealogy (operativa).
 *
 * @param lot         el lote consultado
 * @param originalLot lote original (raiz) de la genealogia
 * @param parentLot   padre directo, o null si el lote es original
 * @param ancestors   ancestros desde el lote original hasta el padre directo
 * @param children    sublotes directos
 * @param tree        arbol completo de la genealogia desde el lote original (divisiones sucesivas)
 * @param events      historial cronologico del lote incluyendo eventos de sus ancestros hasta la division
 */
public record GenealogyResponse(
        LotRef lot,
        LotRef originalLot,
        LotRef parentLot,
        List<LotRef> ancestors,
        List<LotRef> children,
        GenealogyNode tree,
        List<LotEventResponse> events) {

    public record LotRef(UUID id, String code, UUID parentLotId, int depth, BigDecimal quantity,
            BigDecimal availableQuantity, LotUnit unit, Instant createdAt) {
    }

    public record GenealogyNode(UUID id, String code, UUID parentLotId, int depth, BigDecimal quantity,
            BigDecimal availableQuantity, LotUnit unit, Instant createdAt, List<GenealogyNode> children) {
    }
}
