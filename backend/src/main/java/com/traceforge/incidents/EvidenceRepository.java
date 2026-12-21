package com.traceforge.incidents;
import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.jpa.repository.Modifying; import org.springframework.data.jpa.repository.Query; import org.springframework.data.repository.query.Param; import java.time.Instant; import java.util.*;
public interface EvidenceRepository extends JpaRepository<IncidentEvidence,UUID>{
    List<IncidentEvidence> findByIncidentId(UUID incidentId);
    @Modifying
    @Query(value="INSERT INTO incident_evidence (id,incident_id,kind,reference_id,explanation,observed_value,baseline_value,observed_at) VALUES (:id,:incidentId,:kind,:referenceId,:explanation,:observedValue,:baselineValue,:observedAt) ON CONFLICT (incident_id,kind,reference_id) DO NOTHING",nativeQuery=true)
    int insertIfAbsent(@Param("id") UUID id,@Param("incidentId") UUID incidentId,@Param("kind") String kind,
            @Param("referenceId") UUID referenceId,@Param("explanation") String explanation,
            @Param("observedValue") double observedValue,@Param("baselineValue") double baselineValue,
            @Param("observedAt") Instant observedAt);
}
