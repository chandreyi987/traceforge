package com.traceforge.telemetry;

import java.time.Instant;

/** Database-aggregated dashboard values for one five-minute UTC bucket. */
interface TelemetryBucket {
    Instant getBucketTime();
    double getAverageLatencyMs();
    long getRequestCount();
    long getErrorCount();
}
