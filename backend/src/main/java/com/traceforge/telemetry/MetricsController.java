package com.traceforge.telemetry;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.traceforge.identity.MembershipRepository;
import com.traceforge.shared.CurrentUser;

@RestController
@RequestMapping("/api/organizations/{organizationId}/telemetry")
class MetricsController {
    private final EventRepository events;
    private final MembershipRepository members;
    private final CurrentUser current;

    MetricsController(EventRepository events, MembershipRepository members, CurrentUser current) {
        this.events = events;
        this.members = members;
        this.current = current;
    }

    @GetMapping("/summary")
    Object summary(@PathVariable java.util.UUID organizationId, HttpServletRequest request) {
        if (members.findByOrganizationIdAndUserId(organizationId, current.id(request)).isEmpty()) {
            throw new java.util.NoSuchElementException("Organization not found");
        }
        List<TelemetryBucket> buckets = events.summarizeOrganization(organizationId,
                Instant.now().minus(Duration.ofHours(1)));
        long requests = buckets.stream().mapToLong(TelemetryBucket::getRequestCount).sum();
        long errors = buckets.stream().mapToLong(TelemetryBucket::getErrorCount).sum();
        double average = requests == 0 ? 0 : buckets.stream()
                .mapToDouble(b -> b.getAverageLatencyMs() * b.getRequestCount()).sum() / requests;
        List<?> points = buckets.stream().map(b -> Map.of(
                "time", b.getBucketTime().toString(),
                "latencyMs", b.getAverageLatencyMs(),
                "requests", b.getRequestCount(),
                "errors", b.getErrorCount())).toList();
        return Map.of("windowMinutes", 60, "requestCount", requests, "averageLatencyMs", average,
                "errorRate", requests == 0 ? 0 : (double) errors / requests, "points", points);
    }
}
