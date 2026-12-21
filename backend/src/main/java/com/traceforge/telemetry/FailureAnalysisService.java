package com.traceforge.telemetry;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.traceforge.identity.*;
import com.traceforge.incidents.*;

@Service
public class FailureAnalysisService {
    private final PolicyRepository policies; private final AlertRuleRepository alertRules; private final EventRepository events; private final RegisteredServiceRepository services;
    private final IncidentRepository incidents; private final EvidenceRepository evidence; private final IncidentEventRepository incidentEvents;
    public FailureAnalysisService(PolicyRepository policies,AlertRuleRepository alertRules,EventRepository events,RegisteredServiceRepository services,IncidentRepository incidents,EvidenceRepository evidence,IncidentEventRepository incidentEvents){this.policies=policies;this.alertRules=alertRules;this.events=events;this.services=services;this.incidents=incidents;this.evidence=evidence;this.incidentEvents=incidentEvents;}

    @Transactional
    public List<Incident> analyze(UUID organizationId,Project project,List<TelemetryController.SpanInput> batch){
        Map<UUID,List<TelemetryController.SpanInput>> byService=new HashMap<>();batch.forEach(s->byService.computeIfAbsent(s.serviceId(),ignored->new ArrayList<>()).add(s));
        Map<String,DetectionPolicy> config=new HashMap<>();policies.findByProjectIdAndEnabledTrue(project.id).forEach(p->config.put(p.signal,p));
        double latencyLimit=config.containsKey("LATENCY_MS")?config.get("LATENCY_MS").threshold:1000;
        double errorLimit=config.containsKey("ERROR_RATE")?config.get("ERROR_RATE").threshold:.25;
        int latencyWindow=config.containsKey("LATENCY_MS")?config.get("LATENCY_MS").windowSeconds:60;
        int errorWindow=config.containsKey("ERROR_RATE")?config.get("ERROR_RATE").windowSeconds:60;
        Instant evaluatedAt=batch.stream().map(TelemetryController.SpanInput::startedAt).max(Comparator.naturalOrder()).orElse(Instant.now());
        List<AlertRule> severityRules=alertRules.findByProjectIdAndEnabledTrue(project.id);
        Set<UUID> currentIds=batch.stream().map(TelemetryController.SpanInput::spanId).collect(java.util.stream.Collectors.toSet());
        List<UUID> serviceIds=new ArrayList<>(byService.keySet());
        Map<UUID,ServiceTelemetryAggregate> latencyStats=aggregate(events.aggregateWindow(organizationId,project.id,serviceIds,evaluatedAt.minusSeconds(latencyWindow),evaluatedAt));
        Map<UUID,ServiceTelemetryAggregate> errorStats=aggregate(events.aggregateWindow(organizationId,project.id,serviceIds,evaluatedAt.minusSeconds(errorWindow),evaluatedAt));
        Map<UUID,ServiceTelemetryAggregate> baselineStats=aggregate(events.aggregateBaseline(organizationId,project.id,serviceIds,evaluatedAt.minus(Duration.ofDays(1)),evaluatedAt.minusSeconds(latencyWindow),currentIds));
        Map<UUID,Signal> candidates=new HashMap<>();
        for(var entry:byService.entrySet()){
            List<TelemetryController.SpanInput> spans=entry.getValue();
            ServiceTelemetryAggregate latencyAggregate=latencyStats.get(entry.getKey());
            ServiceTelemetryAggregate errorAggregate=errorStats.get(entry.getKey());
            ServiceTelemetryAggregate prior=baselineStats.get(entry.getKey());
            double avg=latencyAggregate==null?0:latencyAggregate.getAverageDurationMs();
            double errorRate=errorAggregate==null||errorAggregate.getRequestCount()==0?0:(double)errorAggregate.getErrorCount()/errorAggregate.getRequestCount();
            double baseline=prior==null?latencyLimit:prior.getAverageDurationMs();
            long priorCount=prior==null?0:prior.getRequestCount();
            boolean latency=avg>=latencyLimit||(priorCount>=5&&avg>=baseline*2);
            if(latency||errorRate>=errorLimit)candidates.put(entry.getKey(),new Signal(avg,errorRate,baseline,spans));
        }
        if(candidates.isEmpty())return List.of();
        // If a slow parent has an anomalous child, treat the parent as affected and prefer the deepest suspect.
        Set<UUID> rootCandidates=likelyRootCandidates(batch,candidates.keySet());Map<UUID,TelemetryController.SpanInput> bySpan=new HashMap<>();batch.forEach(s->bySpan.put(s.spanId(),s));
        List<Incident> created=new ArrayList<>();
        for(UUID serviceId:rootCandidates){Signal signal=candidates.get(serviceId);RegisteredService service=services.findById(serviceId).orElseThrow();
            Severity severity=severityRules.stream().filter(r->(r.signal.equals("LATENCY_MS")&&signal.latencyMs>=r.threshold)||(r.signal.equals("ERROR_RATE")&&signal.errorRate>=r.threshold)).map(r->r.severity).max(Comparator.comparingInt(Severity::ordinal)).orElse(signal.latencyMs>=4000||signal.errorRate>=.5?Severity.CRITICAL:signal.latencyMs>=2000||signal.errorRate>=errorLimit?Severity.HIGH:Severity.MEDIUM);
            Incident incident=incidents.findFirstByOrganizationIdAndProjectIdAndRootServiceIdAndStatusNot(organizationId,project.id,serviceId,IncidentStatus.RESOLVED).orElse(null);
            if(incident==null){String detail=String.format(Locale.ROOT,"%s showed %.0f ms mean latency and %.0f%% server errors. Its historical one-day mean was %.0f ms. This service is a likely source based on its position in correlated spans; the external cause is unconfirmed.",service.name,signal.latencyMs,signal.errorRate*100,signal.baselineMs);double confidence=Math.min(.95,.55+Math.min(.25,signal.latencyMs/10000)+Math.min(.15,signal.errorRate*.3));Instant started=signal.spans.stream().map(TelemetryController.SpanInput::startedAt).min(Comparator.naturalOrder()).orElse(Instant.now());incident=incidents.save(new Incident(organizationId,project.id,serviceId,severity,service.name+" degradation",detail,confidence,started));incidentEvents.save(new IncidentEvent(incident.id,null,"CREATED","Automatically opened from correlated telemetry"));created.add(incident);}
            else if(severity.ordinal()>incident.severity.ordinal()){Severity previous=incident.severity;incident.severity=severity;incidents.save(incident);incidentEvents.save(new IncidentEvent(incident.id,null,"SEVERITY_ESCALATED",previous+" → "+severity));}
            TelemetryController.SpanInput sample=signal.spans.stream().max(Comparator.comparingLong(TelemetryController.SpanInput::durationMs)).orElseThrow();
            evidence.insertIfAbsent(UUID.randomUUID(),incident.id,"SPAN",sample.spanId(),"Root service span: measured latency/status. Diagnosis remains a hypothesis.",sample.durationMs(),signal.baselineMs,sample.startedAt());
            Set<UUID> connectedSpans=signal.spans.stream().map(TelemetryController.SpanInput::spanId).collect(java.util.stream.Collectors.toSet());
            boolean changed=true;while(changed){changed=false;for(TelemetryController.SpanInput candidate:batch){if(connectedSpans.contains(candidate.spanId())){if(candidate.parentSpanId()!=null&&connectedSpans.add(candidate.parentSpanId()))changed=true;}else if(candidate.parentSpanId()!=null&&connectedSpans.contains(candidate.parentSpanId())){connectedSpans.add(candidate.spanId());changed=true;}}}
            for(TelemetryController.SpanInput impacted:batch){if(impacted.serviceId().equals(serviceId)||!connectedSpans.contains(impacted.spanId()))continue;evidence.insertIfAbsent(UUID.randomUUID(),incident.id,"AFFECTED_SPAN",impacted.spanId(),"Correlated service span is on the same request path as the likely source.",impacted.durationMs(),0,impacted.startedAt());}
        }
        return created;
    }
    private Map<UUID,ServiceTelemetryAggregate> aggregate(List<ServiceTelemetryAggregate> rows){Map<UUID,ServiceTelemetryAggregate> result=new HashMap<>();rows.forEach(row->result.put(row.getServiceId(),row));return result;}
    /** Combines persisted observations and the accepted batch for one configured time window. */
    public static WindowStats windowStats(List<TelemetryEvent> history,List<TelemetryController.SpanInput> current,Instant from,Instant to){
        Map<UUID,Observation> observations=new LinkedHashMap<>();
        for(TelemetryEvent e:history)if(!e.observedAt.isBefore(from)&&!e.observedAt.isAfter(to))observations.put(e.spanId,new Observation(e.spanId,e.observedAt,e.durationMs,e.statusCode));
        for(TelemetryController.SpanInput s:current)if(!s.startedAt().isBefore(from)&&!s.startedAt().isAfter(to))observations.put(s.spanId(),new Observation(s.spanId(),s.startedAt(),s.durationMs(),s.statusCode()));
        double average=observations.values().stream().mapToLong(Observation::durationMs).average().orElse(0);
        long errors=observations.values().stream().filter(o->o.statusCode()>=500).count();
        return new WindowStats(observations.size(),average,observations.isEmpty()?0:(double)errors/observations.size());
    }
    public record WindowStats(int requestCount,double averageDurationMs,double errorRate){}
    private record Observation(UUID spanId,Instant observedAt,long durationMs,int statusCode){}
    public static Set<UUID> likelyRootCandidates(List<TelemetryController.SpanInput> spans,Set<UUID> anomalousServices){Map<UUID,UUID> serviceBySpan=new HashMap<>();Map<UUID,TelemetryController.SpanInput> bySpan=new HashMap<>();spans.forEach(s->{serviceBySpan.put(s.spanId(),s.serviceId());bySpan.put(s.spanId(),s);});Set<UUID> affectedParents=new HashSet<>();for(TelemetryController.SpanInput span:spans){UUID parent=span.parentSpanId();while(parent!=null){UUID parentService=serviceBySpan.get(parent);if(parentService==null)break;if(!parentService.equals(span.serviceId())&&anomalousServices.contains(span.serviceId()))affectedParents.add(parentService);TelemetryController.SpanInput parentSpan=bySpan.get(parent);parent=parentSpan==null?null:parentSpan.parentSpanId();}}Set<UUID> roots=new HashSet<>(anomalousServices);roots.removeAll(affectedParents);return roots.isEmpty()?new HashSet<>(anomalousServices):roots;}
    private record Signal(double latencyMs,double errorRate,double baselineMs,List<TelemetryController.SpanInput> spans){}
}
