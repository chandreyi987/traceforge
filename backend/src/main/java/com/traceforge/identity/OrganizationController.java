package com.traceforge.identity;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.traceforge.shared.CurrentUser;

/** Exposes only the organizations in which the authenticated user is a member. */
@RestController
@RequestMapping("/api/organizations")
class OrganizationController {
    private final MembershipRepository memberships;
    private final CurrentUser current;

    OrganizationController(MembershipRepository memberships, CurrentUser current) {
        this.memberships = memberships;
        this.current = current;
    }

    @GetMapping
    List<?> list(HttpServletRequest request) {
        return memberships.findByUserId(current.id(request)).stream()
                .map(m -> Map.of("id", m.organization.id, "name", m.organization.name, "role", m.role))
                .toList();
    }
}
