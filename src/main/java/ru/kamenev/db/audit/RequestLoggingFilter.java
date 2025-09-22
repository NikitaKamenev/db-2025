package ru.kamenev.db.audit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class RequestLoggingFilter extends OncePerRequestFilter {
    private final AuditProperties props;
    private final AuditService audit;

    public RequestLoggingFilter(AuditProperties props, AuditService audit) {
        this.props = props;
        this.audit = audit;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        if (!props.isEnabled() || props.getMode() != AuditProperties.Mode.ALL_REQUESTS) {
            filterChain.doFilter(request, response);
            return;
        }
        String method = request.getMethod();
        String path = request.getRequestURI();
        filterChain.doFilter(request, response);
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String user = auth != null ? auth.getName() : "anonymous";
        audit.requestEvent(method, path, response.getStatus(), user, request.getRemoteAddr());
    }
}


