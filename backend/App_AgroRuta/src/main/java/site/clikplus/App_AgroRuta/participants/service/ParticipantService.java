package site.clikplus.App_AgroRuta.participants.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.criteria.Predicate;
import site.clikplus.App_AgroRuta.common.error.BusinessConflictException;
import site.clikplus.App_AgroRuta.common.error.ResourceNotFoundException;
import site.clikplus.App_AgroRuta.common.error.ValidationErrors;
import site.clikplus.App_AgroRuta.common.web.Paging;
import site.clikplus.App_AgroRuta.participants.domain.Participant;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantType;
import site.clikplus.App_AgroRuta.participants.repository.ParticipantRepository;
import site.clikplus.App_AgroRuta.participants.web.dto.ParticipantDtos.CreateParticipantRequest;

@Service
public class ParticipantService {

    public static final String NOT_FOUND_CODE = "PARTICIPANT_NOT_FOUND";
    public static final String NOT_ACTIVE_CODE = "PARTICIPANT_NOT_ACTIVE";

    private final ParticipantRepository repository;
    private final Clock clock;

    public ParticipantService(ParticipantRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public Participant create(CreateParticipantRequest request) {
        return repository.save(new Participant(request.displayName().trim(), request.participantType(),
                request.capabilities(), Instant.now(clock)));
    }

    @Transactional(readOnly = true)
    public Participant get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE, "Participante no encontrado"));
    }

    @Transactional(readOnly = true)
    public Page<Participant> list(ParticipantType type, ParticipantCapability capability, int page, int size) {
        Specification<Participant> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (type != null) {
                predicates.add(cb.equal(root.get("participantType"), type));
            }
            if (capability != null) {
                predicates.add(cb.isMember(capability, root.get("capabilities")));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
        return repository.findAll(spec, Paging.of(page, size, Sort.by(Sort.Direction.DESC, "registeredAt")));
    }

    /**
     * Valida que el participante exista, este activo, tenga la capacidad con la que declara actuar y que esa
     * capacidad este permitida para la operacion.
     */
    @Transactional(readOnly = true)
    public Participant requireActing(UUID participantId, ParticipantCapability acting,
            Set<ParticipantCapability> allowed, String participantField) {
        Participant participant = repository.findById(participantId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_CODE,
                        "Participante no encontrado (" + participantField + ")"));
        if (!participant.isActive()) {
            throw new BusinessConflictException(NOT_ACTIVE_CODE, "El participante no esta activo", List.of());
        }
        ValidationErrors errors = new ValidationErrors();
        if (!allowed.contains(acting)) {
            errors.add("actingCapability", "no permitida para esta operacion; permitidas: " + allowed);
        } else if (!participant.hasCapability(acting)) {
            errors.add("actingCapability", "el participante no tiene la capacidad " + acting);
        }
        errors.throwIfAny();
        return participant;
    }
}
