package com.traceforge.incidents;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface DependencyRepository extends JpaRepository<ServiceDependency,UUID>{Optional<ServiceDependency> findByOrganizationIdAndProjectIdAndCallerServiceIdAndCalleeServiceId(UUID organizationId,UUID projectId,UUID caller,UUID callee);List<ServiceDependency> findByOrganizationIdAndProjectId(UUID organizationId,UUID projectId);}
