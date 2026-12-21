package com.traceforge.telemetry;
import org.springframework.data.jpa.repository.JpaRepository; import java.time.Instant; import java.util.*;
public interface EventRepository extends JpaRepository<TelemetryEvent,UUID>{List<TelemetryEvent> findByOrganizationIdAndObservedAtAfterOrderByObservedAt(UUID organizationId,Instant since);Optional<TelemetryEvent> findFirstByOrganizationIdAndProjectIdAndServiceIdOrderByObservedAtDesc(UUID organizationId,UUID projectId,UUID serviceId);}
