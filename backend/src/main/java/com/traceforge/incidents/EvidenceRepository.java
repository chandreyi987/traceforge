package com.traceforge.incidents;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface EvidenceRepository extends JpaRepository<IncidentEvidence,UUID>{List<IncidentEvidence> findByIncidentId(UUID incidentId);}
