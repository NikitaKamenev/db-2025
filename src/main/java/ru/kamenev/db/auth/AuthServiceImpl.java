package ru.kamenev.db.auth;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;
import ru.kamenev.db.api.AuthService;
import ru.kamenev.db.audit.AuditService;
import ru.kamenev.db.security.JwtService;

import java.util.HashMap;
import java.util.Map;

@Service
public class AuthServiceImpl implements AuthService {
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditService auditService;

    public AuthServiceImpl(AuthenticationManager authenticationManager, JwtService jwtService, AuditService auditService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.auditService = auditService;
    }

    @Override
    public String login(String username, String password) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, password));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            auditService.authEvent(username, true, null, null);
        } catch (Exception e) {
            auditService.authEvent(username, false, null, null);
            throw e;
        }
        UserDetails principal = (UserDetails) authentication.getPrincipal();
        Map<String, Object> claims = new HashMap<>();
        claims.put("roles", principal.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList());
        return jwtService.generateToken(principal.getUsername(), claims);
    }
}


