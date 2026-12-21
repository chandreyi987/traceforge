package com.traceforge.telemetry;
import org.springframework.data.jpa.repository.JpaRepository; import java.time.Instant; import java.util.*;
public interface SpanRepository extends JpaRepository<SpanRecord,UUID>{List<SpanRecord> findByTraceIdOrderByStartedAt(UUID traceId);List<SpanRecord> findByOrganizationIdAndProjectIdAndStartedAtAfter(UUID organizationId,UUID projectId,Instant since);}
