package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.UUID;
public interface EndpointRepository extends JpaRepository<Endpoint,UUID>{java.util.List<Endpoint> findByServiceIdOrderByMethodAscPathAsc(UUID serviceId);}

