package site.clikplus.App_AgroRuta.lots.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.web.dto.GenealogyResponse;
import site.clikplus.App_AgroRuta.traceability.service.LotHistoryService;
import site.clikplus.App_AgroRuta.traceability.web.dto.LotEventResponse;

/** Consultas de genealogia: lote original, padre, ancestros, sublotes, arbol completo y eventos. */
@Service
public class LotGenealogyService {

    private final LotService lotService;
    private final LotHistoryService historyService;

    public LotGenealogyService(LotService lotService, LotHistoryService historyService) {
        this.lotService = lotService;
        this.historyService = historyService;
    }

    @Transactional(readOnly = true)
    public GenealogyResponse genealogy(UUID lotId) {
        ProductLot lot = lotService.getById(lotId);
        LotFamily family = historyService.familyOf(lot);
        List<ProductLot> ancestors = family.ancestorsOf(lot);
        ProductLot parent = ancestors.isEmpty() ? null : ancestors.get(ancestors.size() - 1);

        List<LotEventResponse> events = historyService.history(lot, true).stream()
                .map(e -> LotEventResponse.of(e.event(), e.lotCode()))
                .toList();

        return new GenealogyResponse(
                ref(lot, family),
                ref(family.root(), family),
                parent == null ? null : ref(parent, family),
                ancestors.stream().map(a -> ref(a, family)).toList(),
                family.childrenOf(lot.getId()).stream().map(c -> ref(c, family)).toList(),
                node(family.root(), family, 0),
                events);
    }

    private static GenealogyResponse.LotRef ref(ProductLot l, LotFamily family) {
        return new GenealogyResponse.LotRef(l.getId(), l.getCode(), l.getParentLotId(), family.depthOf(l),
                Quantities.normalize(l.getQuantity()), Quantities.normalize(l.getAvailableQuantity()), l.getUnit(),
                l.getCreatedAt());
    }

    private static GenealogyResponse.GenealogyNode node(ProductLot l, LotFamily family, int depth) {
        List<GenealogyResponse.GenealogyNode> children = family.childrenOf(l.getId()).stream()
                .map(c -> node(c, family, depth + 1))
                .toList();
        return new GenealogyResponse.GenealogyNode(l.getId(), l.getCode(), l.getParentLotId(), depth,
                Quantities.normalize(l.getQuantity()), Quantities.normalize(l.getAvailableQuantity()), l.getUnit(),
                l.getCreatedAt(), children);
    }
}
