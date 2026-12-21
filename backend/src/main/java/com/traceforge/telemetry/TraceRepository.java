package com.traceforge.telemetry;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.UUID;
public interface TraceRepository extends JpaRepository<TraceRecord,UUID>{}
