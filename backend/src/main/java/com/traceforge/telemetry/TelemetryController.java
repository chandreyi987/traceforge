package com.traceforge.telemetry;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.*;
import com.traceforge.incidents.*;
import com.traceforge.shared.CurrentUser;
import com.traceforge.tracing.W3CTraceContext;

@RestController @RequestMapping("/api/telemetry")
public class TelemetryController {
    private final ProjectRepository projects; private final MembershipRepository members; private final RegisteredServiceRepository services; private final EndpointRepository endpoints;
    private final SpanRepository spans; private final TraceRepository traces; private final EventRepository events; private final BatchRepository batches;
    private final DependencyRepository dependencies; private final FailureAnalysisService analysis; private final CurrentUser current;
    TelemetryController(ProjectRepository p,MembershipRepository m,RegisteredServiceRepository s,EndpointRepository endpoints,SpanRepository spans,TraceRepository traces,EventRepository events,BatchRepository batches,DependencyRepository deps,FailureAnalysisService analysis,CurrentUser c){projects=p;members=m;services=s;this.endpoints=endpoints;this.spans=spans;this.traces=traces;this.events=events;this.batches=batches;dependencies=deps;this.analysis=analysis;current=c;}
    public record SpanInput(@NotNull UUID spanId,UUID traceId,@NotNull UUID serviceId,UUID endpointId,UUID parentSpanId,@NotBlank String operation,@NotNull Instant startedAt,@NotNull @Min(0) Long durationMs,@NotNull @Min(100) @Max(599) Integer statusCode,String errorMessage){}
    record BatchInput(@NotNull UUID projectId,@NotEmpty @Size(max=500) List<@Valid SpanInput> spans){}
    @PostMapping("/batches") @Transactional Object ingest(@RequestHeader("X-Organization-Id") UUID organizationId,@RequestHeader("Idempotency-Key") String idempotencyKey,@Valid @RequestBody BatchInput body,HttpServletRequest request){
        if(idempotencyKey.isBlank()||idempotencyKey.length()>200)throw new IllegalArgumentException("Idempotency-Key must contain 1 to 200 characters");
        String traceState=request.getHeader("tracestate");W3CTraceContext traceContext=W3CTraceContext.parse(request.getHeader("traceparent"),traceState);
        UUID userId=current.id(request); if(members.findByOrganizationIdAndUserId(organizationId,userId).isEmpty())throw new NoSuchElementException("Organization not found");
        Project project=projects.findById(body.projectId()).filter(p->p.organization.id.equals(organizationId)).orElseThrow(()->new NoSuchElementException("Project not found"));
        var existing=batches.findByOrganizationIdAndIdempotencyKey(organizationId,idempotencyKey);if(existing.isPresent())return Map.of("batchId",existing.get().id,"accepted",existing.get().acceptedCount,"duplicate",true);
        Map<UUID,SpanInput> payload=new HashMap<>();body.spans().forEach(x->payload.put(x.spanId(),x));
        Map<UUID,UUID> traceIdsBySpan=new HashMap<>();
        for(SpanInput x:body.spans()){
            RegisteredService service=services.findById(x.serviceId()).filter(s->s.project.id.equals(project.id)).orElseThrow(()->new IllegalArgumentException("Every span service must belong to the selected project"));
            if(x.endpointId()!=null)endpoints.findById(x.endpointId()).filter(e->e.service.id.equals(service.id)).orElseThrow(()->new IllegalArgumentException("Every span endpoint must belong to its service"));
            UUID traceId=resolveTraceId(x,payload,traceContext,organizationId,project.id,traceIdsBySpan,new HashSet<>());
            UUID parentSpanId=parentSpanId(x,traceContext);
            UUID parentService=null;
            SpanInput parentInput=payload.get(parentSpanId);
            if(parentInput!=null)parentService=parentInput.serviceId();
            else if(parentSpanId!=null){SpanRecord parent=spans.findById(parentSpanId).orElse(null);if(parent!=null)parentService=parent.serviceId;}
            UUID callerService=parentService;
            if(callerService!=null&&!callerService.equals(service.id))dependencies.findByOrganizationIdAndProjectIdAndCallerServiceIdAndCalleeServiceId(organizationId,project.id,callerService,service.id).ifPresentOrElse(d->{d.observedCalls++;d.lastObservedAt=x.startedAt();dependencies.save(d);},()->dependencies.save(new ServiceDependency(organizationId,project.id,callerService,service.id,x.startedAt())));
            traceIdsBySpan.put(x.spanId(),traceId);
            TraceRecord trace=traces.findById(traceId).orElseGet(()->traces.save(new TraceRecord(traceId,organizationId,x.startedAt(),traceState)));
            if(!trace.organizationId.equals(organizationId))throw new IllegalArgumentException("Trace ID is already assigned to another organization");
            if(traceState!=null&&!traceState.isBlank())trace.tracestate=traceState;
            spans.save(new SpanRecord(x.spanId(),traceId,parentSpanId,organizationId,project.id,service.id,x.endpointId(),x.operation(),x.startedAt(),x.durationMs(),x.statusCode(),x.errorMessage()));
            events.save(new TelemetryEvent(organizationId,project.id,service.id,x.endpointId(),traceId,x.spanId(),x.startedAt(),x.durationMs(),x.statusCode(),x.errorMessage()));
        }
        batches.save(new TelemetryBatch(organizationId,idempotencyKey,body.spans().size()));
        Map<UUID,SpanInput> correlatedSpans=new LinkedHashMap<>();
        List<UUID> traceIds=new ArrayList<>(new LinkedHashSet<>(traceIdsBySpan.values()));
        for(SpanRecord span:spans.findByOrganizationIdAndProjectIdAndTraceIdInOrderByStartedAtDesc(organizationId,project.id,traceIds,PageRequest.of(0,5000)))correlatedSpans.put(span.spanId,toInput(span));
        body.spans().forEach(span->correlatedSpans.put(span.spanId(),span));
        List<Incident> created=analysis.analyze(organizationId,project,new ArrayList<>(correlatedSpans.values()));
        return Map.of("accepted",body.spans().size(),"incidentsCreated",created.size(),"traceIds",traceIds);
    }
    private UUID resolveTraceId(SpanInput span,Map<UUID,SpanInput> payload,W3CTraceContext context,UUID organizationId,UUID projectId,Map<UUID,UUID> resolved,Set<UUID> resolving){
        UUID existing=resolved.get(span.spanId());if(existing!=null)return existing;
        if(!resolving.add(span.spanId()))throw new IllegalArgumentException("Span parent relationships cannot contain a cycle");
        UUID parentTraceId=null;
        UUID parentSpanId=parentSpanId(span,context);
        if(parentSpanId!=null){
            SpanInput parentInput=payload.get(parentSpanId);
            if(parentInput!=null)parentTraceId=resolveTraceId(parentInput,payload,context,organizationId,projectId,resolved,resolving);
            else {SpanRecord parent=spans.findById(parentSpanId).orElse(null);if(parent!=null){if(!parent.organizationId.equals(organizationId)||!parent.projectId.equals(projectId))throw new IllegalArgumentException("A parent span must belong to the same organization and project");parentTraceId=parent.traceId;}}
        }
        UUID result=span.traceId()!=null?span.traceId():context!=null?context.traceId():parentTraceId!=null?parentTraceId:UUID.nameUUIDFromBytes(span.spanId().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(context!=null&&span.traceId()!=null&&!context.traceId().equals(span.traceId()))throw new IllegalArgumentException("traceparent trace ID does not match the span traceId");
        if(parentTraceId!=null&&!parentTraceId.equals(result))throw new IllegalArgumentException("A child span must use the same trace ID as its parent");
        resolving.remove(span.spanId());resolved.put(span.spanId(),result);return result;
    }
    private UUID parentSpanId(SpanInput span,W3CTraceContext context){return span.parentSpanId()!=null?span.parentSpanId():context==null?null:context.storageParentSpanId();}
    private SpanInput toInput(SpanRecord span){return new SpanInput(span.spanId,span.traceId,span.serviceId,span.endpointId,span.parentSpanId,span.operation,span.startedAt,span.durationMs,span.statusCode,span.errorMessage);}
}
