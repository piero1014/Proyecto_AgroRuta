package site.clikplus.App_AgroRuta.lots.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import site.clikplus.App_AgroRuta.common.error.ApiError;
import site.clikplus.App_AgroRuta.common.error.BusinessValidationException;
import site.clikplus.App_AgroRuta.common.error.ForbiddenOperationException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;
import site.clikplus.App_AgroRuta.lots.repository.ProductLotRepository;
import site.clikplus.App_AgroRuta.lots.web.dto.CreateLotRequest;
import site.clikplus.App_AgroRuta.lots.web.dto.LocationRequest;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.service.ParticipantService;
import site.clikplus.App_AgroRuta.publicaccess.service.PublicTokenService;
import site.clikplus.App_AgroRuta.security.service.CurrentActor;
import site.clikplus.App_AgroRuta.traceability.domain.EventLocation;
import site.clikplus.App_AgroRuta.traceability.domain.LotEvent;
import site.clikplus.App_AgroRuta.traceability.domain.LotEventType;
import site.clikplus.App_AgroRuta.traceability.repository.LotEventRepository;

/** Casos de uso de lotes del Sprint 1: alta (con token publico), consulta por id y listado paginado. */
@Service
public class LotService {

    public static final int MAX_PAGE_SIZE = 100;
    public static final String NOT_FOUND_CODE = "LOT_NOT_FOUND";

    private final ProductLotRepository repository;
    private final LotCodeGenerator codeGenerator;
    private final PublicTokenService publicTokenService;
    private final LotEventRepository eventRepository;
    private final Clock clock;
    private final CurrentActor currentActor;
    private final ParticipantService participantService;

    /** Capacidades que pueden registrar un lote (ADR-042): quien produce o quien acopia/intermedia. */
    public static final Set<ParticipantCapability> REGISTRANT_CAPABILITIES = EnumSet.of(ParticipantCapability.PRODUCER,
            ParticipantCapability.INTERMEDIARY, ParticipantCapability.COLLECTOR);
    public static final String REGISTRATION_NOT_ALLOWED_CODE = "LOT_REGISTRATION_NOT_ALLOWED";

    public LotService(ProductLotRepository repository, LotCodeGenerator codeGenerator,
            PublicTokenService publicTokenService, LotEventRepository eventRepository, Clock clock,
            CurrentActor currentActor, ParticipantService participantService) {
        this.repository = repository;
        this.codeGenerator = codeGenerator;
        this.publicTokenService = publicTokenService;
        this.eventRepository = eventRepository;
        this.clock = clock;
        this.currentActor = currentActor;
        this.participantService = participantService;
    }

    /** Resultado del alta: el lote persistido y la URL publica a codificar en el QR. */
    public record CreatedLot(ProductLot lot, String publicTraceabilityUrl) {
    }

    @Transactional
    public CreatedLot create(CreateLotRequest request) {
        validateCrossFields(request);
        UUID registrant = currentActor.operatorParticipant().orElse(null);
        if (registrant != null) {
            Participant participant = participantService.get(registrant);
            if (!participant.isActive() || participant.getCapabilities().stream().noneMatch(REGISTRANT_CAPABILITIES::contains)) {
                throw new ForbiddenOperationException(REGISTRATION_NOT_ALLOWED_CODE,
                        "Solo un participante activo con capacidad " + REGISTRANT_CAPABILITIES + " puede registrar lotes");
            }
        }

        LocationRequest location = request.productionLocation();
        ProductLot lot = new ProductLot(
                codeGenerator.nextCode(),
                request.productType(),
                request.variety(),
                request.quantity(),
                request.unit(),
                location.description().trim(),
                location.latitude(),
                location.longitude(),
                request.producerName().trim(),
                request.productionDate(),
                request.harvestDate(),
                Instant.now(clock));
        lot.markRegisteredBy(registrant);
        ProductLot saved = repository.save(lot);
        eventRepository.save(LotEvent.system(saved.getId(), LotEventType.LOT_REGISTERED, saved.getCreatedAt(),
                "Lote registrado en la plataforma", null)
                .withLocation(new EventLocation(saved.getLocationDescription(), saved.getLatitude(), saved.getLongitude()))
                .withQuantity(saved.getQuantity(), saved.getUnit()));

        String token = publicTokenService.issueFor(saved).getToken();
        return new CreatedLot(saved, publicTokenService.publicUrl(token));
    }

    @Transactional(readOnly = true)
    public ProductLot getById(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Lote no encontrado"));
    }

    @Transactional(readOnly = true)
    public String activePublicUrl(UUID lotId) {
        return publicTokenService.activePublicUrlFor(lotId).orElse(null);
    }

    @Transactional(readOnly = true)
    public Page<ProductLot> list(int page, int size) {
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();
        if (page < 0) {
            errors.add(new ApiError.FieldErrorDetail("page", "debe ser mayor o igual a 0"));
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.add(new ApiError.FieldErrorDetail("size", "debe estar entre 1 y " + MAX_PAGE_SIZE));
        }
        if (!errors.isEmpty()) {
            throw new BusinessValidationException("Parametros de paginacion invalidos", errors);
        }
        return repository.findAll(PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    private static void validateCrossFields(CreateLotRequest request) {
        List<ApiError.FieldErrorDetail> errors = new ArrayList<>();
        if (request.productionDate() == null && request.harvestDate() == null) {
            errors.add(new ApiError.FieldErrorDetail("harvestDate",
                    "se requiere harvestDate o productionDate"));
        }
        LocationRequest location = request.productionLocation();
        if ((location.latitude() == null) != (location.longitude() == null)) {
            errors.add(new ApiError.FieldErrorDetail("productionLocation",
                    "latitude y longitude deben enviarse juntas"));
        }
        if (!errors.isEmpty()) {
            throw new BusinessValidationException("La solicitud contiene datos invalidos", errors);
        }
    }
}
