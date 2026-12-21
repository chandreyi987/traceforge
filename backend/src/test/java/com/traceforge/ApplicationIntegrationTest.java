package com.traceforge;

import com.traceforge.identity.OrganizationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.*;
import org.springframework.test.web.servlet.client.RestTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.junit.jupiter.api.BeforeEach;
import java.time.Instant;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
class ApplicationIntegrationTest {
    @Container static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18.7");
    @DynamicPropertySource static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("traceforge.auth.secret", () -> "integration-test-secret-long-enough-for-hmac");
    }
    @Autowired OrganizationRepository organizations;
    @LocalServerPort int port;
    RestTestClient http;
    @BeforeEach void createHttpClient(){http=RestTestClient.bindToServer().baseUrl("http://localhost:"+port).build();}
    @Test void springBootStartsAgainstMigratedPostgresSchema() { assertNotNull(organizations.findAll()); }

    @Test void ingestionIsOrganizationScopedAndIdempotent() {
        Map<String,Object> owner=register("owner@example.test");
        Map<String,Object> outsider=register("outsider@example.test");
        http.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email","owner@example.test","password","incorrect-password-123"))
                .exchange().expectStatus().isUnauthorized();
        UUIDs ids=new UUIDs((String)owner.get("accessToken"),(String)owner.get("organizationId"));
        var headers=auth(ids.token());
        var organizationList=http.get().uri("/api/organizations").headers(h->h.addAll(headers)).exchange()
                .expectStatus().isOk().expectBody(new ParameterizedTypeReference<java.util.List<Object>>(){}).returnResult();
        assertEquals(1,organizationList.getResponseBody().size());
        Map<String,Object> project=post("/api/organizations/"+ids.organization()+"/projects",Map.of("name","Checkout"),headers);
        String projectId=(String)project.get("id");
        Map<String,Object> order=post("/api/projects/"+projectId+"/services",Map.of("name","Order"),headers);
        String orderServiceId=(String)order.get("id");
        Map<String,Object> service=post("/api/projects/"+projectId+"/services",Map.of("name","Payment"),headers);
        String serviceId=(String)service.get("id");
        Map<String,Object> endpoint=post("/api/services/"+serviceId+"/endpoints",Map.of("method","POST","path","/payments"),headers);
        var endpointList=http.get().uri("/api/services/"+serviceId+"/endpoints").headers(h->h.addAll(headers)).exchange()
                .expectStatus().isOk().expectBody(new ParameterizedTypeReference<java.util.List<Object>>(){}).returnResult();
        assertEquals(1,endpointList.getResponseBody().size());

        var foreignHeaders=auth((String)outsider.get("accessToken"));
        http.get().uri("/api/organizations/"+ids.organization()+"/projects").headers(h->h.addAll(foreignHeaders))
                .exchange().expectStatus().isNotFound();

        headers.set("X-Organization-Id",ids.organization());
        headers.set("Idempotency-Key","integration-invalid-duration");
        Map<String,Object> invalidSpan=Map.of("spanId","00000000-0000-0000-0000-000000000009","serviceId",serviceId,
                "operation","POST /payments","startedAt",Instant.now().toString(),"statusCode",200);
        http.post().uri("/api/telemetry/batches").headers(h->h.addAll(headers)).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("projectId",projectId,"spans",java.util.List.of(invalidSpan))).exchange().expectStatus().isBadRequest();

        String traceId="00000000-0000-0000-0000-000000000001";
        String parentSpanId="00000000-0000-0000-00f0-67aa0ba902b7";
        String childSpanId="00000000-0000-0000-0000-000000000003";
        String secondChildSpanId="00000000-0000-0000-0000-000000000004";
        headers.set("X-Organization-Id",ids.organization());
        headers.set("Idempotency-Key","integration-checkout-parent");
        Map<String,Object> parent=Map.of("spanId",parentSpanId,"traceId",traceId,"serviceId",orderServiceId,
                "operation","POST /orders","startedAt",Instant.now().minusSeconds(2).toString(),"durationMs",150,"statusCode",200);
        post("/api/telemetry/batches",Map.of("projectId",projectId,"spans",java.util.List.of(parent)),headers);

        headers.set("traceparent","00-00000000000000000000000000000001-00f067aa0ba902b7-01");
        Map<String,Object> child=Map.of("spanId",childSpanId,"serviceId",serviceId,"endpointId",endpoint.get("id"),
                "operation","POST /payments","startedAt",Instant.now().toString(),
                "durationMs",1200,"statusCode",200);
        Map<String,Object> childBatch=Map.of("projectId",projectId,"spans",java.util.List.of(child));
        headers.set("Idempotency-Key","integration-checkout-payment");
        Map<String,Object> accepted=post("/api/telemetry/batches",childBatch,headers);
        assertEquals(1,((Number)accepted.get("accepted")).intValue());
        Map<String,Object> repeated=post("/api/telemetry/batches",childBatch,headers);
        assertEquals(Boolean.TRUE,repeated.get("duplicate"));

        headers.set("Idempotency-Key","integration-checkout-payment-error");
        Map<String,Object> secondChild=Map.of("spanId",secondChildSpanId,"serviceId",serviceId,"endpointId",endpoint.get("id"),
                "operation","POST /payments","startedAt",Instant.now().toString(),"durationMs",2500,
                "statusCode",503,"errorMessage","payment timeout");
        post("/api/telemetry/batches",Map.of("projectId",projectId,"spans",java.util.List.of(secondChild)),headers);

        var traceResult=http.get().uri("/api/traces/"+traceId).headers(h->h.addAll(auth(ids.token()))).exchange()
                .expectStatus().isOk().expectBody(new ParameterizedTypeReference<Map<String,Object>>(){}).returnResult();
        assertEquals(3,((java.util.List<?>)traceResult.getResponseBody().get("spans")).size());
        var dependencies=http.get().uri("/api/projects/"+projectId+"/dependencies").headers(h->h.addAll(auth(ids.token()))).exchange()
                .expectStatus().isOk().expectBody(new ParameterizedTypeReference<java.util.List<Object>>(){}).returnResult();
        assertEquals(1,dependencies.getResponseBody().size());
        var incidentResult=http.get().uri("/api/organizations/"+ids.organization()+"/incidents")
                .headers(h->h.addAll(auth(ids.token()))).exchange()
                .expectStatus().isOk().expectBody(new ParameterizedTypeReference<java.util.List<Object>>(){}).returnResult();
        assertEquals(1,incidentResult.getResponseBody().size());
        Map<?,?> incident=(Map<?,?>)incidentResult.getResponseBody().getFirst();
        assertEquals(serviceId,incident.get("rootServiceId").toString());
        assertEquals("CRITICAL",incident.get("severity"));
        assertEquals(3,((java.util.List<?>)incident.get("evidence")).size());
        assertTrue(((java.util.List<?>)incident.get("events")).stream().map(e->(Map<?,?>)e)
                .anyMatch(e->"SEVERITY_ESCALATED".equals(e.get("type"))));
        assertTrue(((java.util.List<?>)incident.get("evidence")).stream().map(e->(Map<?,?>)e)
                .anyMatch(e->parentSpanId.equals(e.get("referenceId").toString())));
        var metrics=http.get().uri("/api/organizations/"+ids.organization()+"/telemetry/summary")
                .headers(h->h.addAll(headers)).exchange().expectStatus().isOk()
                .expectBody(new ParameterizedTypeReference<Map<String,Object>>(){}).returnResult().getResponseBody();
        assertEquals(3,((Number)metrics.get("requestCount")).intValue());
    }

    private Map<String,Object> register(String email){
        return post("/api/auth/register",Map.of("email",email,"password","integration-password-123","organizationName","Test Workspace"),new HttpHeaders());
    }
    private Map<String,Object> post(String path,Object body,HttpHeaders headers){return http.post().uri(path).headers(h->h.addAll(headers)).contentType(MediaType.APPLICATION_JSON).body(body).exchange().expectStatus().is2xxSuccessful().expectBody(new ParameterizedTypeReference<Map<String,Object>>(){}).returnResult().getResponseBody();}
    private HttpHeaders auth(String token){HttpHeaders headers=new HttpHeaders();headers.setBearerAuth(token);headers.setContentType(MediaType.APPLICATION_JSON);return headers;}
    private record UUIDs(String token,String organization){}
}
