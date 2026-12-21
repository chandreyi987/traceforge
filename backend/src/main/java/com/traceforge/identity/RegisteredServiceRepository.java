package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface RegisteredServiceRepository extends JpaRepository<RegisteredService,UUID>{List<RegisteredService> findByProjectId(UUID projectId);}
