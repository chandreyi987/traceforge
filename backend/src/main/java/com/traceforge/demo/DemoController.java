package com.traceforge.demo;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.traceforge.identity.*;
import com.traceforge.incidents.*;
import com.traceforge.telemetry.*;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api/demo")
class DemoController {
    private final ProjectRepository projects; private final RegisteredServiceRepository services; private final OrganizationRepository orgs; private final MembershipRepository members;
    private final IncidentRepository incidents; private final TraceRepository traces; private final SpanRepository spans; private final EventRepository events; private final DependencyRepository dependencies; private final PolicyRepository policies; private final AlertRuleRepository alertRules; private final FailureAnalysisService analysis; private final CurrentUser current;
    DemoController(ProjectRepository p,RegisteredServiceRepository s,OrganizationRepository o,MembershipRepository m,IncidentRepository i,TraceRepository t,SpanRepository sp,EventRepository ev,DependencyRepository d,PolicyRepository policies,AlertRuleRepository alertRules,FailureAnalysisService analysis,CurrentUser c){projects=p;services=s;orgs=o;members=m;incidents=i;traces=t;spans=sp;events=ev;dependencies=d;this.policies=policies;this.alertRules=alertRules;this.analysis=analysis;current=c;}
    @PostMapping("/scenario") @Transactional Object run(@RequestHeader("X-Organization-Id") UUID organizationId,@RequestParam(defaultValue="false") boolean degradePayment,HttpServletRequest request){
        UUID user=current.id(request);OrganizationMember membership=members.findByOrganizationIdAndUserId(organizationId,user).orElseThrow(()->new NoSuchElementException("Organization not found"));if(membership.role==Role.MEMBER)throw new IllegalArgumentException("OWNER or ADMIN membership is required to create demo resources");
        Organization org=orgs.findById(organizationId).orElseThrow();Project project=projects.findByOrganizationId(organizationId).stream().filter(p->p.name.equals("TraceForge Demo" )).findFirst().orElseGet(()->projects.save(new Project(org,"TraceForge Demo","Three-service request path for TraceForge failure analysis.")));
        if(policies.findByProjectIdAndEnabledTrue(project.id).isEmpty()){policies.save(new DetectionPolicy(project,"LATENCY_MS",1000));policies.save(new DetectionPolicy(project,"ERROR_RATE",.25));alertRules.save(new AlertRule(project,"LATENCY_MS",2000,Severity.HIGH));alertRules.save(new AlertRule(project,"LATENCY_MS",4000,Severity.CRITICAL));alertRules.save(new AlertRule(project,"ERROR_RATE",.25,Severity.HIGH));alertRules.save(new AlertRule(project,"ERROR_RATE",.5,Severity.CRITICAL));}
        Map<String,RegisteredService> byName=new LinkedHashMap<>();for(String name:List.of("User Service","Order Service","Payment Service")){RegisteredService svc=services.findByProjectId(project.id).stream().filter(s->s.name.equals(name)).findFirst().orElseGet(()->services.save(new RegisteredService(project,name)));byName.put(name,svc);}
        UUID trace=UUID.randomUUID();Instant start=Instant.now();UUID rootSpan=UUID.randomUUID(), orderSpan=UUID.randomUUID(), paymentSpan=UUID.randomUUID();
        long userMs=45, paymentMs=degradePayment?4500:120, orderMs=paymentMs+80;int paymentStatus=degradePayment?503:200;
        saveSpan(org,project,byName.get("User Service"),trace,rootSpan,null,"GET /users/42",start,userMs,200,null);
        saveSpan(org,project,byName.get("Order Service"),trace,orderSpan,rootSpan,"POST /orders",start.plusMillis(5),orderMs,200,null);
        saveSpan(org,project,byName.get("Payment Service"),trace,paymentSpan,orderSpan,"POST /payments/authorize",start.plusMillis(20),paymentMs,paymentStatus,degradePayment?"Simulated payment provider timeout":null);
        dependency(org.id,project.id,byName.get("User Service").id,byName.get("Order Service").id,start);dependency(org.id,project.id,byName.get("Order Service").id,byName.get("Payment Service").id,start);
        List<TelemetryController.SpanInput> batch=List.of(new TelemetryController.SpanInput(rootSpan,trace,byName.get("User Service").id,null,null,"GET /users/42",start,userMs,200,null),new TelemetryController.SpanInput(orderSpan,trace,byName.get("Order Service").id,null,rootSpan,"POST /orders",start.plusMillis(5),orderMs,200,null),new TelemetryController.SpanInput(paymentSpan,trace,byName.get("Payment Service").id,null,orderSpan,"POST /payments/authorize",start.plusMillis(20),paymentMs,paymentStatus,degradePayment?"Simulated payment provider timeout":null));
        analysis.analyze(org.id,project,batch);Incident incident=degradePayment?incidents.findFirstByOrganizationIdAndProjectIdAndRootServiceIdAndStatusNot(org.id,project.id,byName.get("Payment Service").id,IncidentStatus.RESOLVED).orElse(null):null;
        return Map.of("projectId",project.id,"traceId",trace,"services",List.of("User Service","Order Service","Payment Service"),"paymentDegraded",degradePayment,"paymentLatencyMs",paymentMs,"incidentId",incident==null?"":incident.id.toString(),"message",degradePayment?"Payment degradation simulated; inspect the new incident and trace.":"Healthy request recorded; enable degradation to exercise detection.");
    }
    private void saveSpan(Organization org,Project project,RegisteredService service,UUID trace,UUID span,UUID parent,String operation,Instant at,long duration,int status,String error){traces.findById(trace).orElseGet(()->traces.save(new TraceRecord(trace,org.id,at)));spans.save(new SpanRecord(span,trace,parent,org.id,project.id,service.id,null,operation,at,duration,status,error));events.save(new TelemetryEvent(org.id,project.id,service.id,null,trace,span,at,duration,status,error));}
    private void dependency(UUID org,UUID project,UUID caller,UUID callee,Instant at){dependencies.findByOrganizationIdAndProjectIdAndCallerServiceIdAndCalleeServiceId(org,project,caller,callee).ifPresentOrElse(d->{d.observedCalls++;d.lastObservedAt=at;dependencies.save(d);},()->dependencies.save(new ServiceDependency(org,project,caller,callee,at)));}
}
