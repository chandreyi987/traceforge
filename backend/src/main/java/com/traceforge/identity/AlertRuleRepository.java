package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface AlertRuleRepository extends JpaRepository<AlertRule,UUID>{List<AlertRule> findByProjectIdAndEnabledTrue(UUID projectId);}
