package com.traceforge;

import com.traceforge.telemetry.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RootCauseRankingTest {
    @Test void detectionWindowIncludesRecentPersistedTelemetryAndCurrentBatchOnce(){
        UUID service=UUID.randomUUID(),project=UUID.randomUUID(),org=UUID.randomUUID(),oldSpan=UUID.randomUUID(),newSpan=UUID.randomUUID();
        Instant now=Instant.now(),start=now.minusSeconds(60);
        TelemetryEvent persisted=new TelemetryEvent(org,project,service,null,null,oldSpan,now.minusSeconds(20),800,503,"timeout");
        var current=new TelemetryController.SpanInput(newSpan,null,service,null,null,"request",now,1200L,200,null);
        var stats=FailureAnalysisService.windowStats(List.of(persisted),List.of(current),start,now);
        assertEquals(2,stats.requestCount());assertEquals(1000,stats.averageDurationMs());assertEquals(.5,stats.errorRate());
        var outside=FailureAnalysisService.windowStats(List.of(persisted),List.of(current),now.minusSeconds(10),now);
        assertEquals(1,outside.requestCount());
    }
    @Test void prefersAnomalousChildOverItsSlowParent(){
        UUID user=UUID.randomUUID(),order=UUID.randomUUID(),payment=UUID.randomUUID();UUID root=UUID.randomUUID(),middle=UUID.randomUUID(),leaf=UUID.randomUUID();Instant now=Instant.now();
        List<TelemetryController.SpanInput> trace=List.of(new TelemetryController.SpanInput(root,UUID.randomUUID(),user,null,null,"user",now,40L,200,null),new TelemetryController.SpanInput(middle,UUID.randomUUID(),order,null,root,"order",now,4500L,200,null),new TelemetryController.SpanInput(leaf,UUID.randomUUID(),payment,null,middle,"payment",now,4400L,503,"timeout"));
        assertEquals(Set.of(payment),FailureAnalysisService.likelyRootCandidates(trace,Set.of(order,payment)));
    }
    @Test void keepsIndependentAnomalousServicesAsSeparateCandidates(){UUID first=UUID.randomUUID(),second=UUID.randomUUID();var span=new TelemetryController.SpanInput(UUID.randomUUID(),UUID.randomUUID(),first,null,null,"first",Instant.now(),5000L,503,"failed");assertEquals(Set.of(first,second),FailureAnalysisService.likelyRootCandidates(List.of(span),Set.of(first,second)));}
}
