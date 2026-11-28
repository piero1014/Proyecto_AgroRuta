package site.clikplus.App_AgroRuta.publicaccess.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import site.clikplus.App_AgroRuta.publicaccess.domain.PublicLotToken;
import site.clikplus.App_AgroRuta.publicaccess.domain.PublicTokenStatus;

public interface PublicLotTokenRepository extends JpaRepository<PublicLotToken, UUID> {

    @Query("select t from PublicLotToken t join fetch t.lot where t.token = :token and t.status = :status")
    Optional<PublicLotToken> findWithLotByTokenAndStatus(@Param("token") String token,
            @Param("status") PublicTokenStatus status);

    /** Verificacion barata (indice unico por token) usada cuando la ficha sale de la cache. */
    boolean existsByTokenAndStatus(String token, PublicTokenStatus status);

    Optional<PublicLotToken> findFirstByLot_IdAndStatusOrderByCreatedAtDesc(UUID lotId, PublicTokenStatus status);
}
