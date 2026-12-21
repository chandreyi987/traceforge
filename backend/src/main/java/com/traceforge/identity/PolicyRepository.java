package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface PolicyRepository extends JpaRepository<DetectionPolicy,UUID>{List<DetectionPolicy> findByProjectIdAndEnabledTrue(UUID projectId);}
