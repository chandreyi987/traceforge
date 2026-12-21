package com.traceforge;

import com.traceforge.telemetry.*;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RootCauseRankingTest {
    @Test void prefersAnomalousChildOverItsSlowParent(){
        UUID user=UUID.randomUUID(),order=UUID.randomUUID(),payment=UUID.randomUUID();UUID root=UUID.randomUUID(),middle=UUID.randomUUID(),leaf=UUID.randomUUID();Instant now=Instant.now();
        List<TelemetryController.SpanInput> trace=List.of(new TelemetryController.SpanInput(root,UUID.randomUUID(),user,null,null,"user",now,40,200,null),new TelemetryController.SpanInput(middle,UUID.randomUUID(),order,null,root,"order",now,4500,200,null),new TelemetryController.SpanInput(leaf,UUID.randomUUID(),payment,null,middle,"payment",now,4400,503,"timeout"));
        assertEquals(Set.of(payment),FailureAnalysisService.likelyRootCandidates(trace,Set.of(order,payment)));
    }
    @Test void keepsIndependentAnomalousServicesAsSeparateCandidates(){UUID first=UUID.randomUUID(),second=UUID.randomUUID();var span=new TelemetryController.SpanInput(UUID.randomUUID(),UUID.randomUUID(),first,null,null,"first",Instant.now(),5000,503,"failed");assertEquals(Set.of(first,second),FailureAnalysisService.likelyRootCandidates(List.of(span),Set.of(first,second)));}
}
