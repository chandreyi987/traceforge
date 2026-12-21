package com.traceforge.telemetry;

import jakarta.servlet.http.HttpServletRequest;
import java.time.*;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.MembershipRepository;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api/organizations/{organizationId}/telemetry")
class MetricsController {
    private final EventRepository events; private final MembershipRepository members; private final CurrentUser current;
    MetricsController(EventRepository events,MembershipRepository members,CurrentUser current){this.events=events;this.members=members;this.current=current;}
    @GetMapping("/summary") Object summary(@PathVariable UUID organizationId,HttpServletRequest request){if(members.findByOrganizationIdAndUserId(organizationId,current.id(request)).isEmpty())throw new NoSuchElementException("Organization not found");Instant since=Instant.now().minus(Duration.ofHours(1));List<TelemetryEvent> all=events.findByOrganizationIdAndObservedAtAfterOrderByObservedAt(organizationId,since);Map<Long,List<TelemetryEvent>> buckets=new TreeMap<>();for(TelemetryEvent e:all){long k=(e.observedAt.toEpochMilli()/300000)*300000;buckets.computeIfAbsent(k,x->new ArrayList<>()).add(e);}List<?> points=buckets.entrySet().stream().map(x->{List<TelemetryEvent> es=x.getValue();return Map.of("time",Instant.ofEpochMilli(x.getKey()).toString(),"latencyMs",es.stream().mapToLong(v->v.durationMs).average().orElse(0),"requests",es.size(),"errors",es.stream().filter(v->v.statusCode>=500).count());}).toList();double avg=all.stream().mapToLong(e->e.durationMs).average().orElse(0);long failures=all.stream().filter(e->e.statusCode>=500).count();return Map.of("windowMinutes",60,"requestCount",all.size(),"averageLatencyMs",avg,"errorRate",all.isEmpty()?0:(double)failures/all.size(),"points",points);}
}
