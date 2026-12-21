package com.traceforge.telemetry;

import com.traceforge.identity.*;
import com.traceforge.incidents.*;
import com.traceforge.shared.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/projects/{projectId}/dependencies")
class DependencyController {
    private final ProjectRepository projects; private final MembershipRepository members; private final DependencyRepository dependencies; private final RegisteredServiceRepository services; private final CurrentUser current;
    DependencyController(ProjectRepository projects,MembershipRepository members,DependencyRepository dependencies,RegisteredServiceRepository services,CurrentUser current){this.projects=projects;this.members=members;this.dependencies=dependencies;this.services=services;this.current=current;}
    @GetMapping List<?> list(@PathVariable UUID projectId,HttpServletRequest request){Project project=projects.findById(projectId).orElseThrow(()->new NoSuchElementException("Project not found"));if(members.findByOrganizationIdAndUserId(project.organization.id,current.id(request)).isEmpty())throw new NoSuchElementException("Project not found");Map<UUID,String> names=new HashMap<>();services.findByProjectId(projectId).forEach(s->names.put(s.id,s.name));return dependencies.findByOrganizationIdAndProjectId(project.organization.id,projectId).stream().map(d->Map.of("callerServiceId",d.callerServiceId,"callerService",names.getOrDefault(d.callerServiceId,"unknown"),"calleeServiceId",d.calleeServiceId,"calleeService",names.getOrDefault(d.calleeServiceId,"unknown"),"observedCalls",d.observedCalls,"lastObservedAt",d.lastObservedAt)).toList();}
}
