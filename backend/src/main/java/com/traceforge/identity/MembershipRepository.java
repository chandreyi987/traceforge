package com.traceforge.identity;
import org.springframework.data.jpa.repository.JpaRepository; import java.util.*;
public interface MembershipRepository extends JpaRepository<OrganizationMember,UUID>{Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId,UUID userId);List<OrganizationMember> findByOrganizationId(UUID organizationId);List<OrganizationMember> findByUserId(UUID userId);}
