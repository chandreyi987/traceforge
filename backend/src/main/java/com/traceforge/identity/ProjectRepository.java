package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface ProjectRepository extends JpaRepository<Project,UUID>{List<Project> findByOrganizationId(UUID organizationId);}
