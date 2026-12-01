package com.dadap.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    public record Me(String username, String role) {}

    @GetMapping("/api/me")
    Me me(Authentication auth) {
        return of(auth);
    }

    static Me of(Authentication auth) {
        String role = auth.getAuthorities().stream().map(a -> a.getAuthority().replace("ROLE_", ""))
                .filter(r -> r.equals("ADMIN") || r.equals("AGENT") || r.equals("TECH") || r.equals("CUSTOMER")).findFirst().orElse("CUSTOMER");
        return new Me(auth.getName(), role);
    }

    static void write(HttpServletResponse res, Authentication auth) throws IOException {
        Me me = of(auth);
        res.setContentType("application/json;charset=UTF-8");
        res.getWriter().write("{\"username\":\"" + me.username() + "\",\"role\":\"" + me.role() + "\"}");
    }
}
