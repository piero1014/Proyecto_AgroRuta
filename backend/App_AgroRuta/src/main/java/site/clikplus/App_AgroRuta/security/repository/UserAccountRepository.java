package site.clikplus.App_AgroRuta.security.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import site.clikplus.App_AgroRuta.security.domain.UserAccount;
import site.clikplus.App_AgroRuta.security.domain.UserRole;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByRole(UserRole role);

    /** Cuentas que representan al participante (destinatarios de notificaciones privadas). */
    List<UserAccount> findByParticipantId(UUID participantId);
}
