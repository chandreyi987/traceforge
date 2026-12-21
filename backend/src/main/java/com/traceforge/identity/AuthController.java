package com.traceforge.identity;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import com.traceforge.security.TokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;

@RestController @RequestMapping("/api/auth")
class AuthController {
    private final UserRepository users; private final OrganizationRepository organizations; private final MembershipRepository members; private final TokenService tokens;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder(12);
    AuthController(UserRepository users, OrganizationRepository organizations, MembershipRepository members, TokenService tokens) { this.users=users; this.organizations=organizations; this.members=members; this.tokens=tokens; }
    record Register(@Email @NotBlank String email, @NotBlank @Size(min=12,max=100) String password, @NotBlank @Size(max=100) String organizationName) {}
    record Login(@Email @NotBlank String email, @NotBlank String password) {}
    record AuthResult(String accessToken, UUID userId, String email, UUID organizationId, String organizationName) {}
    @PostMapping("/register") @Transactional AuthResult register(@Valid @RequestBody Register request) {
        String email=request.email().trim().toLowerCase(Locale.ROOT);
        if(users.findByEmailIgnoreCase(email).isPresent()) throw new IllegalArgumentException("Email is already registered");
        UserAccount user=users.save(new UserAccount(email,passwords.encode(request.password())));
        Organization org=organizations.save(new Organization(request.organizationName().trim()));
        members.save(new OrganizationMember(org,user,Role.OWNER));
        return new AuthResult(tokens.issue(user.id,email),user.id,email,org.id,org.name);
    }
    @PostMapping("/login") AuthResult login(@Valid @RequestBody Login request) {
        UserAccount user=users.findByEmailIgnoreCase(request.email().trim()).orElseThrow(()->new BadCredentialsException("Invalid email or password"));
        if(!passwords.matches(request.password(),user.passwordHash)) throw new BadCredentialsException("Invalid email or password");
        OrganizationMember member=members.findByUserId(user.id).stream().findFirst().orElseThrow(()->new IllegalArgumentException("User has no organization membership"));
        return new AuthResult(tokens.issue(user.id,user.email),user.id,user.email,member.organization.id,member.organization.name);
    }
}

