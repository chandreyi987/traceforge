package com.traceforge.telemetry;

import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.MembershipRepository;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api/traces")
class TraceController {
    private final TraceRepository traces; private final SpanRepository spans; private final MembershipRepository members; private final CurrentUser current;
    TraceController(TraceRepository t,SpanRepository s,MembershipRepository m,CurrentUser c){traces=t;spans=s;members=m;current=c;}
    @GetMapping("/{traceId}") Object get(@PathVariable UUID traceId,HttpServletRequest request){UUID user=current.id(request);TraceRecord trace=traces.findById(traceId).filter(t->members.findByOrganizationIdAndUserId(t.organizationId,user).isPresent()).orElseThrow(()->new NoSuchElementException("Trace not found"));return Map.of("traceId",trace.traceId,"startedAt",trace.startedAt,"tracestate",Objects.toString(trace.tracestate,""),"spans",spans.findByTraceIdOrderByStartedAtDesc(traceId,PageRequest.of(0,1000)).stream().sorted(Comparator.comparing(s->s.startedAt)).map(s->Map.of("spanId",s.spanId,"parentSpanId",Objects.toString(s.parentSpanId,""),"serviceId",s.serviceId,"operation",s.operation,"startedAt",s.startedAt,"durationMs",s.durationMs,"statusCode",s.statusCode,"errorMessage",Objects.toString(s.errorMessage,""))).toList());}
}

