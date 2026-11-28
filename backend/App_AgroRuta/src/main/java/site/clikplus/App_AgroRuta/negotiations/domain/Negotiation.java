package site.clikplus.App_AgroRuta.negotiations.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import site.clikplus.App_AgroRuta.participants.domain.ParticipantCapability;

/**
 * Negociacion entre quien inicia (requester) y quien publico (recipient). Las partes alternan turnos:
 * solo puede contraofertar, aceptar o rechazar la parte que NO hizo la ultima propuesta.
 * {@code @Version} evita que dos acciones simultaneas (p. ej. aceptar y contraofertar) se apliquen ambas.
 */
@Entity
@Table(name = "negotiations")
public class Negotiation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "market", nullable = false, length = 20)
    private NegotiationMarket market;

    @Column(name = "product_listing_id")
    private UUID productListingId;

    @Column(name = "transport_listing_id")
    private UUID transportListingId;

    @Column(name = "requester_participant_id", nullable = false)
    private UUID requesterParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "requester_capability", nullable = false, length = 20)
    private ParticipantCapability requesterCapability;

    @Column(name = "recipient_participant_id", nullable = false)
    private UUID recipientParticipantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "recipient_capability", nullable = false, length = 20)
    private ParticipantCapability recipientCapability;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private NegotiationStatus status;

    /** Solo transporte: detalles del servicio (se copian de la solicitud o los indica quien contrata). */
    @Column(name = "cargo_description", length = 200)
    private String cargoDescription;

    @Column(name = "pickup_location_description", length = 255)
    private String pickupLocationDescription;

    @Column(name = "delivery_location_description", length = 255)
    private String deliveryLocationDescription;

    @Column(name = "service_date")
    private LocalDate serviceDate;

    @Column(name = "accepted_proposal_id")
    private UUID acceptedProposalId;

    @Column(name = "close_reason", length = 500)
    private String closeReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @OneToMany(mappedBy = "negotiation", cascade = { CascadeType.PERSIST, CascadeType.MERGE })
    @OrderBy("sequenceNumber ASC")
    private List<NegotiationProposal> proposals = new ArrayList<>();

    protected Negotiation() {
        // JPA
    }

    private Negotiation(NegotiationMarket market, UUID requesterId, ParticipantCapability requesterCapability,
            UUID recipientId, ParticipantCapability recipientCapability, Instant now) {
        this.market = market;
        this.requesterParticipantId = requesterId;
        this.requesterCapability = requesterCapability;
        this.recipientParticipantId = recipientId;
        this.recipientCapability = recipientCapability;
        this.status = NegotiationStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Negotiation forProductListing(UUID listingId, UUID requesterId, ParticipantCapability requesterCap,
            UUID recipientId, ParticipantCapability recipientCap, ProposalTerms first, Instant now) {
        Negotiation n = new Negotiation(NegotiationMarket.PRODUCT, requesterId, requesterCap, recipientId,
                recipientCap, now);
        n.productListingId = listingId;
        n.proposals.add(new NegotiationProposal(n, 1, first, now));
        return n;
    }

    public static Negotiation forTransportListing(UUID listingId, UUID requesterId,
            ParticipantCapability requesterCap, UUID recipientId, ParticipantCapability recipientCap,
            String cargoDescription, String pickup, String delivery, LocalDate serviceDate, ProposalTerms first,
            Instant now) {
        Negotiation n = new Negotiation(NegotiationMarket.TRANSPORT, requesterId, requesterCap, recipientId,
                recipientCap, now);
        n.transportListingId = listingId;
        n.cargoDescription = cargoDescription;
        n.pickupLocationDescription = pickup;
        n.deliveryLocationDescription = delivery;
        n.serviceDate = serviceDate;
        n.proposals.add(new NegotiationProposal(n, 1, first, now));
        return n;
    }

    public boolean isParty(UUID participantId) {
        return requesterParticipantId.equals(participantId) || recipientParticipantId.equals(participantId);
    }

    public NegotiationProposal lastProposal() {
        return proposals.get(proposals.size() - 1);
    }

    /** true si le corresponde actuar (responder) a este participante. */
    public boolean isTurnOf(UUID participantId) {
        return isParty(participantId) && !lastProposal().getProposedByParticipantId().equals(participantId);
    }

    public void counteroffer(ProposalTerms terms, Instant now) {
        requireOpen();
        proposals.add(new NegotiationProposal(this, proposals.size() + 1, terms, now));
        status = NegotiationStatus.COUNTEROFFERED;
        updatedAt = now;
    }

    public void accept(Instant now) {
        requireOpen();
        acceptedProposalId = lastProposal().getId();
        close(NegotiationStatus.ACCEPTED, null, now);
    }

    public void reject(String reason, Instant now) {
        requireOpen();
        close(NegotiationStatus.REJECTED, reason, now);
    }

    public void cancel(String reason, Instant now) {
        requireOpen();
        close(NegotiationStatus.CANCELLED, reason, now);
    }

    public void expire(Instant now) {
        requireOpen();
        close(NegotiationStatus.EXPIRED, "La ultima propuesta vencio sin respuesta", now);
    }

    private void close(NegotiationStatus finalStatus, String reason, Instant now) {
        status = finalStatus;
        closeReason = reason;
        closedAt = now;
        updatedAt = now;
    }

    private void requireOpen() {
        if (!status.isOpen()) {
            throw new IllegalStateException("La negociacion ya esta finalizada: " + status);
        }
    }

    public UUID getId() {
        return id;
    }

    public NegotiationMarket getMarket() {
        return market;
    }

    public UUID getProductListingId() {
        return productListingId;
    }

    public UUID getTransportListingId() {
        return transportListingId;
    }

    public UUID getRequesterParticipantId() {
        return requesterParticipantId;
    }

    public ParticipantCapability getRequesterCapability() {
        return requesterCapability;
    }

    public UUID getRecipientParticipantId() {
        return recipientParticipantId;
    }

    public ParticipantCapability getRecipientCapability() {
        return recipientCapability;
    }

    public NegotiationStatus getStatus() {
        return status;
    }

    public String getCargoDescription() {
        return cargoDescription;
    }

    public String getPickupLocationDescription() {
        return pickupLocationDescription;
    }

    public String getDeliveryLocationDescription() {
        return deliveryLocationDescription;
    }

    public LocalDate getServiceDate() {
        return serviceDate;
    }

    public UUID getAcceptedProposalId() {
        return acceptedProposalId;
    }

    public String getCloseReason() {
        return closeReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public List<NegotiationProposal> getProposals() {
        return List.copyOf(proposals);
    }
}
