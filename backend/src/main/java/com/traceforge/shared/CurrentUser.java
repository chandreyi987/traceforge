package com.traceforge.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.stereotype.Component;
import com.traceforge.security.TokenService;

@Component
public class CurrentUser {
    public UUID id(HttpServletRequest request) {
        Object value = request.getAttribute("principal");
        if (value instanceof TokenService.Principal principal) return principal.userId();
        throw new IllegalArgumentException("Authentication required");
    }
}
