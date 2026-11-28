package site.clikplus.App_AgroRuta.lots.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.BusinessValidationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.util.Quantities;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.web.dto.SubdivideLotRequest;
import site.clikplus.App_AgroRuta.publicaccess.service.PublicTokenService;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;

/**
 * Division de un lote en sublotes.
 * <ul>
 * <li>El lote padre se bloquea (SELECT ... FOR UPDATE) durante la transaccion: dos divisiones simultaneas
 * del mismo lote se serializan y la segunda ve el disponible ya reducido.</li>
 * <li>La suma de las partes no puede superar {@code availableQuantity}; la BD ademas impide que el
 * disponible sea negativo (CHECK).</li>
 * <li>Se registra SUBDIVIDED en el padre y CREATED_FROM_SUBDIVISION en cada sublote.</li>
 * <li>La division ocurre en el instante en que el servidor la registra (no se admite fecha retroactiva).</li>
 * </ul>
 */
@Service
public class LotSubdivisionService {

    public static final String INSUFFICIENT_QUANTITY_CODE = "INSUFFICIENT_AVAILABLE_QUANTITY";
    private static final int MAX_DESCRIPTION = 500;

    private final ProductLotRepository lotRepository;
    private final LotEventRepository eventRepository;
    private final LotCodeGenerator codeGenerator;
    private final PublicTokenService publicTokenService;
    private final Clock clock;

    public LotSubdivisionService(ProductLotRepository lotRepository, LotEventRepository eventRepository,
            LotCodeGenerator codeGenerator, PublicTokenService publicTokenService, Clock clock) {
        this.lotRepository = lotRepository;
        this.eventRepository = eventRepository;
        this.codeGenerator = codeGenerator;
        this.publicTokenService = publicTokenService;
        this.clock = clock;
    }

    public record SubdivisionResult(LotEvent subdivisionEvent, ProductLot parent,
            List<LotService.CreatedLot> subLots) {
    }

    @Transactional
    public SubdivisionResult subdivide(UUID parentId, SubdivideLotRequest request) {
        ProductLot parent = lotRepository.findByIdForUpdate(parentId)
                .orElseThrow(() -> new ResourceNotFoundException(LotService.NOT_FOUND_CODE, "Lote no encontrado"));

        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < request.parts().size(); i++) {
            SubdivideLotRequest.Part part = request.parts().get(i);
            if (part.unit() != parent.getUnit()) {
                errors.add(new ApiError.FieldErrorDetail("parts[" + i + "].unit",
                        "debe ser " + parent.getUnit() + " (unidad del lote padre)"));
            }
            total = total.add(part.quantity());
        }
        if (!errors.isEmpty()) {
            throw new BusinessValidationException("La solicitud contiene datos invalidos", errors);
        }
        if (total.compareTo(parent.getAvailableQuantity()) > 0) {
            throw new BusinessConflictException(INSUFFICIENT_QUANTITY_CODE,
                    "La suma de los sublotes supera la cantidad disponible del lote",
                    List.of(new ApiError.FieldErrorDetail("parts",
                            "solicitado " + Quantities.normalize(total).toPlainString() + " " + parent.getUnit()
                                    + ", disponible " + Quantities.normalize(parent.getAvailableQuantity())
                                            .toPlainString() + " " + parent.getUnit())));
        }

        Instant now = Instant.now(clock);
        parent.allocateForSubdivision(total, now);

        List<ProductLot> children = new ArrayList<>();
        for (SubdivideLotRequest.Part part : request.parts()) {
            children.add(lotRepository.save(ProductLot.subLotOf(parent, codeGenerator.nextCode(), part.quantity(), now)));
        }

        String actorName = request.actorName() == null || request.actorName().isBlank() ? null
                : request.actorName().trim();
        LotEvent subdivided = LotEvent.system(parent.getId(), LotEventType.SUBDIVIDED, now,
                parentDescription(parent, children, total), actorName)
                .withQuantity(total, parent.getUnit());
        eventRepository.save(subdivided);

        List<LotService.CreatedLot> created = new ArrayList<>();
        for (ProductLot child : children) {
            eventRepository.save(LotEvent.system(child.getId(), LotEventType.CREATED_FROM_SUBDIVISION, now,
                    "Sublote creado por division del lote " + parent.getCode() + " ("
                            + Quantities.normalize(child.getQuantity()).toPlainString() + " " + child.getUnit() + ")",
                    actorName)
                    .withQuantity(child.getQuantity(), child.getUnit())
                    .withRelatedLot(parent.getId())
                    .withRelatedEvent(subdivided.getId()));
            String token = publicTokenService.issueFor(child).getToken();
            created.add(new LotService.CreatedLot(child, publicTokenService.publicUrl(token)));
        }
        return new SubdivisionResult(subdivided, parent, created);
    }

    private static String parentDescription(ProductLot parent, List<ProductLot> children, BigDecimal total) {
        StringBuilder sb = new StringBuilder("Lote dividido en ").append(children.size()).append(" sublotes: ");
        for (int i = 0; i < children.size(); i++) {
            ProductLot c = children.get(i);
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(c.getCode()).append(" (").append(Quantities.normalize(c.getQuantity()).toPlainString())
                    .append(' ').append(c.getUnit()).append(')');
        }
        String full = sb.toString();
        if (full.length() <= MAX_DESCRIPTION) {
            return full;
        }
        return "Lote dividido en " + children.size() + " sublotes (total "
                + Quantities.normalize(total).toPlainString() + " " + parent.getUnit() + ")";
    }
}
