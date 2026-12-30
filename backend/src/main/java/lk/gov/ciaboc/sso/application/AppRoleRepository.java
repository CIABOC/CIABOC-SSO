package lk.gov.ciaboc.sso.application;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppRoleRepository extends JpaRepository<AppRole, UUID> {

    List<AppRole> findByApplicationIdOrderBySortOrderAscNameAsc(UUID applicationId);

    Optional<AppRole> findByApplicationClientIdAndCode(String clientId, String code);
}
