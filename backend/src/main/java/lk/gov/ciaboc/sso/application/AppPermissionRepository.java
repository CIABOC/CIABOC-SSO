package lk.gov.ciaboc.sso.application;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppPermissionRepository extends JpaRepository<AppPermission, UUID> {

    List<AppPermission> findByApplicationIdOrderBySortOrderAscNameAsc(UUID applicationId);
}
