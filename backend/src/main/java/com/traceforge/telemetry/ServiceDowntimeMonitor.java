package com.traceforge.telemetry;

import com.traceforge.identity.*;
import com.traceforge.incidents.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;

/** Finds registered services that have stopped reporting telemetry for their configured interval. */
@Service
public class ServiceDowntimeMonitor {
    private final RegisteredServiceRepository services;
    private final PolicyRepository policies;
    private final AlertRuleRepository alertRules;
    private final EventRepository events;
    private final IncidentRepository incidents;
    private final EvidenceRepository evidence;
    private final IncidentEventRepository incidentEvents;

    public ServiceDowntimeMonitor(RegisteredServiceRepository services, PolicyRepository policies,
            AlertRuleRepository alertRules, EventRepository events, IncidentRepository incidents,
            EvidenceRepository evidence, IncidentEventRepository incidentEvents) {
        this.services = services; this.policies = policies; this.alertRules = alertRules;
        this.events = events; this.incidents = incidents; this.evidence = evidence;
        this.incidentEvents = incidentEvents;
    }

    @Scheduled(fixedDelayString="${traceforge.detection.downtime-check-ms:60000}", initialDelayString="${traceforge.detection.downtime-check-ms:60000}")
    @Transactional
    public void checkForDowntime() {
        Instant now = Instant.now();
        for (RegisteredService service : services.findAll()) {
            var project = service.project;
            var policy = policies.findByProjectIdAndEnabledTrue(project.id).stream()
                    .filter(p -> p.signal.equals("DOWNTIME_SECONDS")).findFirst().orElse(null);
            long thresholdSeconds = policy == null ? 300 : Math.max(30, (long) policy.threshold);
            Instant lastSeen = events.findFirstByOrganizationIdAndProjectIdAndServiceIdOrderByObservedAtDesc(
                    project.organization.id, project.id, service.id).map(e -> e.observedAt).orElse(service.createdAt);
            long silence = now.getEpochSecond() - lastSeen.getEpochSecond();
            if (silence < thresholdSeconds) continue;
            var open = incidents.findFirstByOrganizationIdAndProjectIdAndRootServiceIdAndStatusNot(
                    project.organization.id, project.id, service.id, IncidentStatus.RESOLVED);
            if (open.isPresent()) continue;
            var rule = alertRules.findByProjectIdAndEnabledTrue(project.id).stream()
                    .filter(r -> r.signal.equals("DOWNTIME_SECONDS") && silence >= r.threshold)
                    .max(Comparator.comparingDouble(r -> r.threshold)).orElse(null);
            Severity severity = rule == null ? Severity.HIGH : rule.severity;
            Incident incident = incidents.save(new Incident(project.organization.id, project.id, service.id,
                    severity, service.name + " telemetry missing", service.name + " has not reported telemetry for "
                    + silence + " seconds. This is a downtime suspicion based on telemetry silence.", 0.65, lastSeen));
            evidence.insertIfAbsent(java.util.UUID.randomUUID(), incident.id, "DOWNTIME", service.id,
                    "No telemetry was observed for this registered service during the configured downtime interval.",
                    silence, thresholdSeconds, now);
            incidentEvents.save(new IncidentEvent(incident.id, null, "DETECTED", "Scheduled telemetry silence check"));
        }
    }
}
