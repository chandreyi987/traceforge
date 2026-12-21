package com.traceforge.telemetry;
import org.springframework.data.jpa.repository.JpaRepository; import org.springframework.data.jpa.repository.Query; import org.springframework.data.repository.query.Param; import java.time.Instant; import java.util.*;
public interface EventRepository extends JpaRepository<TelemetryEvent,UUID>{
    List<TelemetryEvent> findByOrganizationIdAndObservedAtAfterOrderByObservedAt(UUID organizationId,Instant since);
    Optional<TelemetryEvent> findFirstByOrganizationIdAndProjectIdAndServiceIdOrderByObservedAtDesc(UUID organizationId,UUID projectId,UUID serviceId);

    @Query(value="""
        SELECT date_trunc('hour', observed_at) + floor(extract(minute FROM observed_at) / 5) * interval '5 minutes' AS \"bucketTime\",
               AVG(duration_ms) AS \"averageLatencyMs\", COUNT(*) AS \"requestCount\",
               COUNT(*) FILTER (WHERE status_code >= 500) AS \"errorCount\"
        FROM telemetry_events
        WHERE organization_id = :organizationId AND observed_at >= :since
        GROUP BY 1 ORDER BY 1
        """, nativeQuery=true)
    List<TelemetryBucket> summarizeOrganization(@Param("organizationId") UUID organizationId,@Param("since") Instant since);

    @Query(value="""
        SELECT service_id AS "serviceId", AVG(duration_ms) AS "averageDurationMs", COUNT(*) AS "requestCount",
               COUNT(*) FILTER (WHERE status_code >= 500) AS "errorCount"
        FROM telemetry_events
        WHERE organization_id = :organizationId AND project_id = :projectId
          AND service_id IN (:serviceIds) AND observed_at >= :from AND observed_at <= :to
        GROUP BY service_id
        """, nativeQuery=true)
    List<ServiceTelemetryAggregate> aggregateWindow(@Param("organizationId") UUID organizationId,
            @Param("projectId") UUID projectId, @Param("serviceIds") Collection<UUID> serviceIds,
            @Param("from") Instant from, @Param("to") Instant to);

    @Query(value="""
        SELECT service_id AS "serviceId", AVG(duration_ms) AS "averageDurationMs", COUNT(*) AS "requestCount",
               COUNT(*) FILTER (WHERE status_code >= 500) AS "errorCount"
        FROM telemetry_events
        WHERE organization_id = :organizationId AND project_id = :projectId
          AND service_id IN (:serviceIds) AND observed_at >= :from AND observed_at < :to
          AND span_id NOT IN (:excludedSpanIds)
        GROUP BY service_id
        """, nativeQuery=true)
    List<ServiceTelemetryAggregate> aggregateBaseline(@Param("organizationId") UUID organizationId,
            @Param("projectId") UUID projectId, @Param("serviceIds") Collection<UUID> serviceIds,
            @Param("from") Instant from, @Param("to") Instant to,
            @Param("excludedSpanIds") Collection<UUID> excludedSpanIds);
}
