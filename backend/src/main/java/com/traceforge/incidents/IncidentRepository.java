package com.traceforge.incidents;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface IncidentRepository extends JpaRepository<Incident,UUID>{List<Incident> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);Optional<Incident> findFirstByOrganizationIdAndProjectIdAndRootServiceIdAndStatusNot(UUID organizationId,UUID projectId,UUID rootServiceId,IncidentStatus status);}
