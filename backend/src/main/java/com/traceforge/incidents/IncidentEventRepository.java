package com.traceforge.incidents;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface IncidentEventRepository extends JpaRepository<IncidentEvent,UUID>{List<IncidentEvent> findByIncidentIdOrderByOccurredAt(UUID incidentId);}
