package com.traceforge.telemetry;

import java.util.UUID;

/** Projection returned by PostgreSQL when it aggregates telemetry by service. */
interface ServiceTelemetryAggregate {
    UUID getServiceId();
    Double getAverageDurationMs();
    Long getRequestCount();
    Long getErrorCount();
}

