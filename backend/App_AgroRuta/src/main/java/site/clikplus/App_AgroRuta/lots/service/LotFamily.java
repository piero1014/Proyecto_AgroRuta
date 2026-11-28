package site.clikplus.App_AgroRuta.lots.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import site.clikplus.App_AgroRuta.lots.domain.ProductLot;

/**
 * Genealogia completa de un lote original (raiz y todos sus descendientes), cargada con una sola consulta
 * por {@code rootLotId}. Soporta divisiones sucesivas de cualquier profundidad.
 */
public final class LotFamily {

    private final ProductLot root;
    private final Map<UUID, ProductLot> byId = new LinkedHashMap<>();
    private final Map<UUID, List<ProductLot>> childrenByParent = new LinkedHashMap<>();

    public LotFamily(List<ProductLot> members) {
        ProductLot foundRoot = null;
        for (ProductLot lot : members) {
            byId.put(lot.getId(), lot);
            if (lot.isOriginal()) {
                foundRoot = lot;
            } else {
                childrenByParent.computeIfAbsent(lot.getParentLotId(), k -> new ArrayList<>()).add(lot);
            }
        }
        if (foundRoot == null) {
            throw new IllegalStateException("Genealogia sin lote original");
        }
        this.root = foundRoot;
    }

    public ProductLot root() {
        return root;
    }

    public ProductLot get(UUID id) {
        return byId.get(id);
    }

    public List<ProductLot> childrenOf(UUID lotId) {
        return childrenByParent.getOrDefault(lotId, List.of());
    }

    /** Ancestros desde el lote original hasta el padre directo (vacio si el lote es original). */
    public List<ProductLot> ancestorsOf(ProductLot lot) {
        List<ProductLot> ancestors = new ArrayList<>();
        UUID parentId = lot.getParentLotId();
        while (parentId != null) {
            ProductLot parent = byId.get(parentId);
            if (parent == null) {
                throw new IllegalStateException("Genealogia inconsistente: falta el lote " + parentId);
            }
            ancestors.add(parent);
            parentId = parent.getParentLotId();
        }
        Collections.reverse(ancestors);
        return ancestors;
    }

    /** Profundidad en la genealogia: 0 para el lote original. */
    public int depthOf(ProductLot lot) {
        return ancestorsOf(lot).size();
    }
}
