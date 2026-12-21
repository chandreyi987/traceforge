package com.traceforge.incidents;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.MembershipRepository;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api")
class IncidentController {
    private final IncidentRepository incidents; private final EvidenceRepository evidence; private final IncidentEventRepository events; private final MembershipRepository members; private final CurrentUser current;
    IncidentController(IncidentRepository i,EvidenceRepository e,IncidentEventRepository events,MembershipRepository m,CurrentUser c){incidents=i;evidence=e;this.events=events;members=m;current=c;}
    @GetMapping("/organizations/{organizationId}/incidents") List<?> list(@PathVariable UUID organizationId,HttpServletRequest request){authorize(organizationId,request);return incidents.findByOrganizationIdOrderByCreatedAtDesc(organizationId).stream().map(this::view).toList();}
    @GetMapping("/incidents/{incidentId}") Object get(@PathVariable UUID incidentId,HttpServletRequest request){Incident i=incidents.findById(incidentId).orElseThrow(()->new NoSuchElementException("Incident not found"));authorize(i.organizationId,request);return view(i);}
    @PostMapping("/incidents/{incidentId}/acknowledge") @Transactional Object acknowledge(@PathVariable UUID incidentId,HttpServletRequest request){Incident i=owned(incidentId,request);if(i.status==IncidentStatus.RESOLVED)throw new IllegalArgumentException("Resolved incidents cannot be acknowledged");i.status=IncidentStatus.ACKNOWLEDGED;events.save(new IncidentEvent(i.id,current.id(request),"ACKNOWLEDGED","Incident acknowledged"));return view(i);}
    @PostMapping("/incidents/{incidentId}/resolve") @Transactional Object resolve(@PathVariable UUID incidentId,HttpServletRequest request){Incident i=owned(incidentId,request);i.status=IncidentStatus.RESOLVED;i.resolvedAt=Instant.now();events.save(new IncidentEvent(i.id,current.id(request),"RESOLVED","Incident resolved"));return view(i);}
    private Incident owned(UUID id,HttpServletRequest r){Incident i=incidents.findById(id).orElseThrow(()->new NoSuchElementException("Incident not found"));authorize(i.organizationId,r);return i;}
    private void authorize(UUID org,HttpServletRequest r){if(members.findByOrganizationIdAndUserId(org,current.id(r)).isEmpty())throw new NoSuchElementException("Organization not found");}
    private Object view(Incident i){Map<String,Object> result=new LinkedHashMap<>();result.put("id",i.id);result.put("projectId",i.projectId);result.put("rootServiceId",i.rootServiceId);result.put("title",i.title);result.put("severity",i.severity);result.put("status",i.status);result.put("diagnosis",i.diagnosis);result.put("confidence",i.confidence);result.put("startedAt",i.startedAt);result.put("createdAt",i.createdAt);result.put("evidence",evidence.findByIncidentId(i.id).stream().map(e->Map.of("kind",e.kind,"referenceId",e.referenceId,"explanation",e.explanation,"observedValue",e.observedValue,"baselineValue",e.baselineValue,"observedAt",e.observedAt)).toList());result.put("events",events.findByIncidentIdOrderByOccurredAt(i.id).stream().map(e->Map.of("type",e.eventType,"details",e.details,"occurredAt",e.occurredAt)).toList());return result;}
}
