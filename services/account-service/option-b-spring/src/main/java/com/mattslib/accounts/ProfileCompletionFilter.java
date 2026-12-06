package com.mattslib.accounts;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * When a signed-in user arrives at /oauth2/authorize for an app whose required fields they have
 * not filled, send them to the profile form first, then back to the same authorize URL.
 *
 * <p>This is what lets each app ask for its own extra details without the app writing any code.
 */
@Component
public class ProfileCompletionFilter extends OncePerRequestFilter {

    private final AccountService service;

    public ProfileCompletionFilter(AccountService service) {
        this.service = service;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !("GET".equals(request.getMethod()) && "/oauth2/authorize".equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String appId = request.getParameter("client_id");
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && appId != null) {
            Account account = service.byUsername(auth.getName());
            if (!service.missingRequired(account.getId(), appId).isEmpty()) {
                String back = request.getRequestURI() + "?" + request.getQueryString();
                response.sendRedirect(request.getContextPath() + "/complete-profile?app="
                        + URLEncoder.encode(appId, StandardCharsets.UTF_8)
                        + "&continue=" + URLEncoder.encode(back, StandardCharsets.UTF_8));
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
