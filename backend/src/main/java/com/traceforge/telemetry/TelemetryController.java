package com.traceforge.telemetry;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.*;
import com.traceforge.incidents.*;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api/telemetry")
public class TelemetryController {
    private final ProjectRepository projects; private final MembershipRepository members; private final RegisteredServiceRepository services; private final EndpointRepository endpoints;
    private final SpanRepository spans; private final TraceRepository traces; private final EventRepository events; private final BatchRepository batches;
    private final DependencyRepository dependencies; private final FailureAnalysisService analysis; private final CurrentUser current;
    TelemetryController(ProjectRepository p,MembershipRepository m,RegisteredServiceRepository s,EndpointRepository endpoints,SpanRepository spans,TraceRepository traces,EventRepository events,BatchRepository batches,DependencyRepository deps,FailureAnalysisService analysis,CurrentUser c){projects=p;members=m;services=s;this.endpoints=endpoints;this.spans=spans;this.traces=traces;this.events=events;this.batches=batches;dependencies=deps;this.analysis=analysis;current=c;}
    public record SpanInput(@NotNull UUID spanId,UUID traceId,@NotNull UUID serviceId,UUID endpointId,UUID parentSpanId,@NotBlank String operation,@NotNull Instant startedAt,@Min(0) long durationMs,@Min(100) @Max(599) int statusCode,String errorMessage){}
    record BatchInput(@NotNull UUID projectId,@NotEmpty @Size(max=500) List<@Valid SpanInput> spans){}
    @PostMapping("/batches") @Transactional Object ingest(@RequestHeader("X-Organization-Id") UUID organizationId,@RequestHeader("Idempotency-Key") String idempotencyKey,@Valid @RequestBody BatchInput body,HttpServletRequest request){
        if(idempotencyKey.isBlank()||idempotencyKey.length()>200)throw new IllegalArgumentException("Idempotency-Key must contain 1 to 200 characters");
        String traceState=request.getHeader("tracestate");if(traceState!=null&&traceState.length()>512)throw new IllegalArgumentException("tracestate must not exceed 512 characters");
        UUID userId=current.id(request); if(members.findByOrganizationIdAndUserId(organizationId,userId).isEmpty())throw new NoSuchElementException("Organization not found");
        Project project=projects.findById(body.projectId()).filter(p->p.organization.id.equals(organizationId)).orElseThrow(()->new NoSuchElementException("Project not found"));
        var existing=batches.findByOrganizationIdAndIdempotencyKey(organizationId,idempotencyKey);if(existing.isPresent())return Map.of("batchId",existing.get().id,"accepted",existing.get().acceptedCount,"duplicate",true);
        Map<UUID,SpanInput> payload=new HashMap<>();body.spans().forEach(x->payload.put(x.spanId(),x));
        Map<UUID,UUID> serviceBySpan=new HashMap<>();
        for(SpanInput x:body.spans()){
            RegisteredService service=services.findById(x.serviceId()).filter(s->s.project.id.equals(project.id)).orElseThrow(()->new IllegalArgumentException("Every span service must belong to the selected project"));
            if(x.endpointId()!=null)endpoints.findById(x.endpointId()).filter(e->e.service.id.equals(service.id)).orElseThrow(()->new IllegalArgumentException("Every span endpoint must belong to its service"));
            UUID traceId=traceId(request,x.traceId(),x.spanId()); UUID parentService=serviceBySpan.get(x.parentSpanId());
            if(parentService==null&&x.parentSpanId()!=null){SpanInput parent=payload.get(x.parentSpanId());if(parent!=null)parentService=parent.serviceId();}
            UUID callerService=parentService;
            if(callerService!=null&&!callerService.equals(service.id))dependencies.findByOrganizationIdAndProjectIdAndCallerServiceIdAndCalleeServiceId(organizationId,project.id,callerService,service.id).ifPresentOrElse(d->{d.observedCalls++;d.lastObservedAt=x.startedAt();dependencies.save(d);},()->dependencies.save(new ServiceDependency(organizationId,project.id,callerService,service.id,x.startedAt())));
            serviceBySpan.put(x.spanId(),service.id);
            TraceRecord trace=traces.findById(traceId).orElseGet(()->traces.save(new TraceRecord(traceId,organizationId,x.startedAt(),traceState)));
            if(!trace.organizationId.equals(organizationId))throw new IllegalArgumentException("Trace ID is already assigned to another organization");
            spans.save(new SpanRecord(x.spanId(),traceId,x.parentSpanId(),organizationId,project.id,service.id,x.endpointId(),x.operation(),x.startedAt(),x.durationMs(),x.statusCode(),x.errorMessage()));
            events.save(new TelemetryEvent(organizationId,project.id,service.id,x.endpointId(),traceId,x.spanId(),x.startedAt(),x.durationMs(),x.statusCode(),x.errorMessage()));
        }
        batches.save(new TelemetryBatch(organizationId,idempotencyKey,body.spans().size()));
        List<Incident> created=analysis.analyze(organizationId,project,body.spans());
        return Map.of("accepted",body.spans().size(),"incidentsCreated",created.size(),"traceIds",body.spans().stream().map(s->traceId(request,s.traceId(),s.spanId())).distinct().toList());
    }
    private UUID traceId(HttpServletRequest request,UUID supplied,UUID span){String header=request.getHeader("traceparent");if(header!=null){String[] p=header.trim().split("-");if(p.length==4&&p[0].matches("[0-9a-fA-F]{2}")&&!p[0].equalsIgnoreCase("ff")&&p[1].matches("[0-9a-fA-F]{32}")&&!p[1].matches("0{32}")&&p[2].matches("[0-9a-fA-F]{16}")&&!p[2].matches("0{16}")&&p[3].matches("[0-9a-fA-F]{2}"))return UUID.fromString(p[1].substring(0,8)+"-"+p[1].substring(8,12)+"-"+p[1].substring(12,16)+"-"+p[1].substring(16,20)+"-"+p[1].substring(20));}return supplied!=null?supplied:UUID.nameUUIDFromBytes(span.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
}
