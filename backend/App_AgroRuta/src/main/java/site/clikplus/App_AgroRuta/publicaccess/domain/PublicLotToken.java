package site.clikplus.App_AgroRuta.publicaccess.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import site.clikplus.App_AgroRuta.lots.domain.ProductLot;

/**
 * Relacion token publico -> lote. El token es opaco, aleatorio y no secuencial; se guarda separado del
 * lote para permitir revocacion/rotacion sin alterar la identidad del lote (contracts/api-conventions.md, QR).
 */
@Entity
@Table(name = "public_lot_tokens")
public class PublicLotToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "token", nullable = false, unique = true, length = 128)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lot_id", nullable = false)
    private ProductLot lot;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PublicTokenStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected PublicLotToken() {
        // JPA
    }

    public PublicLotToken(String token, ProductLot lot, Instant createdAt) {
        this.token = token;
        this.lot = lot;
        this.status = PublicTokenStatus.ACTIVE;
        this.createdAt = createdAt;
    }

    /** Revoca el token (preparado para rotacion; el endpoint se implementara en un sprint posterior). */
    public void revoke(Instant when) {
        this.status = PublicTokenStatus.REVOKED;
        this.revokedAt = when;
    }

    public UUID getId() {
        return id;
    }

    public String getToken() {
        return token;
    }

    public ProductLot getLot() {
        return lot;
    }

    public PublicTokenStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
