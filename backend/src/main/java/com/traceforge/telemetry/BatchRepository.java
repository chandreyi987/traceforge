package com.traceforge.telemetry;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface BatchRepository extends JpaRepository<TelemetryBatch,UUID>{Optional<TelemetryBatch> findByOrganizationIdAndIdempotencyKey(UUID organizationId,String key);}
