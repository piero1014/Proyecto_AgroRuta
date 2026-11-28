package site.clikplus.App_AgroRuta.traceability.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.service.LotFamily;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;

/**
 * Construye el historial cronologico de un lote.
 * <p>
 * Con ancestros: para un sublote se incluyen tambien los eventos de cada ancestro ocurridos hasta el momento
 * en que se separo la rama correspondiente (division). Los eventos posteriores del padre se refieren a la
 * cantidad remanente u otros sublotes y no forman parte de la historia de este sublote.
 */
@Service
public class LotHistoryService {

    /**
     * Orden cronologico por occurredAt y recordedAt; ante empate (p. ej. SUBDIVIDED en el padre y
     * CREATED_FROM_SUBDIVISION en el sublote, registrados en el mismo instante) el evento del ancestro va
     * primero, que es el orden causal.
     */
    private static final Comparator<HistoryEntry> CHRONOLOGICAL = Comparator
            .comparing((HistoryEntry e) -> e.event().getOccurredAt())
            .thenComparing(e -> e.event().getRecordedAt())
            .thenComparingInt(HistoryEntry::lotDepth);

    private final LotEventRepository eventRepository;
    private final ProductLotRepository lotRepository;

    public LotHistoryService(LotEventRepository eventRepository, ProductLotRepository lotRepository) {
        this.eventRepository = eventRepository;
        this.lotRepository = lotRepository;
    }

    /** Evento del historial junto con el codigo y la profundidad genealogica del lote al que pertenece. */
    public record HistoryEntry(LotEvent event, String lotCode, int lotDepth) {
    }

    @Transactional(readOnly = true)
    public LotFamily familyOf(ProductLot lot) {
        return new LotFamily(lotRepository.findByRootLotIdOrderByCreatedAtAscCodeAsc(lot.getRootLotId()));
    }

    @Transactional(readOnly = true)
    public List<HistoryEntry> history(ProductLot lot, boolean includeAncestors) {
        List<HistoryEntry> entries = new ArrayList<>();
        if (includeAncestors && !lot.isOriginal()) {
            List<ProductLot> ancestors = familyOf(lot).ancestorsOf(lot);
            addEvents(entries, lot, null, ancestors.size());
            ProductLot branch = lot;
            for (int i = ancestors.size() - 1; i >= 0; i--) {
                ProductLot ancestor = ancestors.get(i);
                addEvents(entries, ancestor, branchStart(branch), i);
                branch = ancestor;
            }
        } else {
            addEvents(entries, lot, null, 0);
        }
        entries.sort(CHRONOLOGICAL);
        return entries;
    }

    /** Instante en que el lote se separo de su padre (evento CREATED_FROM_SUBDIVISION, o su alta). */
    private Instant branchStart(ProductLot subLot) {
        return eventRepository.findFirstByLotIdAndEventType(subLot.getId(), LotEventType.CREATED_FROM_SUBDIVISION)
                .map(LotEvent::getOccurredAt)
                .orElse(subLot.getCreatedAt());
    }

    private void addEvents(List<HistoryEntry> entries, ProductLot lot, Instant until, int depth) {
        for (LotEvent event : eventRepository.findByLotIdOrderByOccurredAtAscRecordedAtAsc(lot.getId())) {
            if (until == null || !event.getOccurredAt().isAfter(until)) {
                entries.add(new HistoryEntry(event, lot.getCode(), depth));
            }
        }
    }
}
