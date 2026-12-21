package com.traceforge.identity;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import com.traceforge.shared.CurrentUser;

@RestController @RequestMapping("/api/organizations/{organizationId}/members")
class MemberController {
    private final OrganizationRepository organizations; private final MembershipRepository memberships; private final UserRepository users; private final CurrentUser current;
    MemberController(OrganizationRepository organizations,MembershipRepository memberships,UserRepository users,CurrentUser current){this.organizations=organizations;this.memberships=memberships;this.users=users;this.current=current;}
    record AddMember(@Email @NotBlank String email,@NotNull Role role){}
    @GetMapping List<?> list(@PathVariable UUID organizationId,HttpServletRequest request){authorize(organizationId,request,false);return memberships.findByOrganizationId(organizationId).stream().map(m->Map.of("userId",m.user.id,"email",m.user.email,"role",m.role)).toList();}
    @PostMapping @Transactional Object add(@PathVariable UUID organizationId,@Valid @RequestBody AddMember body,HttpServletRequest request){OrganizationMember actor=authorize(organizationId,request,true);if(body.role()==Role.OWNER)throw new IllegalArgumentException("Owner transfer is not supported; invite an ADMIN instead");if(actor.role!=Role.OWNER&&body.role()==Role.ADMIN)throw new IllegalArgumentException("Only an OWNER can add an ADMIN");UserAccount user=users.findByEmailIgnoreCase(body.email().trim()).orElseThrow(()->new NoSuchElementException("Register this user before adding them to the organization"));if(memberships.findByOrganizationIdAndUserId(organizationId,user.id).isPresent())throw new IllegalArgumentException("User is already a member");Organization organization=organizations.findById(organizationId).orElseThrow();OrganizationMember member=memberships.save(new OrganizationMember(organization,user,body.role()));return Map.of("userId",member.user.id,"email",member.user.email,"role",member.role);}
    private OrganizationMember authorize(UUID organizationId,HttpServletRequest request,boolean write){OrganizationMember actor=memberships.findByOrganizationIdAndUserId(organizationId,current.id(request)).orElseThrow(()->new NoSuchElementException("Organization not found"));if(write&&actor.role==Role.MEMBER)throw new IllegalArgumentException("OWNER or ADMIN membership is required");return actor;}
}
