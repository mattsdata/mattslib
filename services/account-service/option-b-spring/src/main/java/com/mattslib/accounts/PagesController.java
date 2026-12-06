package com.mattslib.accounts;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.security.web.savedrequest.SavedRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** The pages a person sees: sign in, sign up, fill an app's extra fields, and "my account". */
@Controller
public class PagesController {

    private final AccountService service;
    private final AppsProperties apps;
    private final UserDetailsService users;
    private final RequestCache requestCache = new HttpSessionRequestCache();
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public PagesController(AccountService service, AppsProperties apps, UserDetailsService users) {
        this.service = service;
        this.apps = apps;
        this.users = users;
    }

    @GetMapping("/login")
    String login(HttpServletRequest request, HttpServletResponse response, Model model) {
        String appId = appFromSavedRequest(request, response);
        model.addAttribute("appId", appId);
        model.addAttribute("app", apps.app(appId));
        return "login";
    }

    @GetMapping("/signup")
    String signupForm(@RequestParam(name = "app", required = false) String appId, Model model) {
        fillSignupModel(model, appId, Map.of(), Map.of());
        return "signup";
    }

    @PostMapping("/signup")
    String signup(@RequestParam(name = "app", required = false) String appId,
                  @RequestParam Map<String, String> form,
                  HttpServletRequest request, HttpServletResponse response, Model model) {
        try {
            Account account = service.register(form.get("username"), form.get("email"),
                    form.get("password"), appId, appFields(form));
            signIn(account.getUsername(), request, response);
        } catch (AccountService.ValidationException e) {
            Map<String, String> keep = new LinkedHashMap<>(form);
            keep.remove("password");
            fillSignupModel(model, appId, keep, e.getErrors());
            return "signup";
        }
        SavedRequest saved = requestCache.getRequest(request, response);
        return "redirect:" + (saved != null ? saved.getRedirectUrl() : "/");
    }

    @GetMapping("/complete-profile")
    String completeForm(@RequestParam("app") String appId,
                        @RequestParam(name = "continue", required = false) String next,
                        Principal principal, Model model) {
        Account account = service.byUsername(principal.getName());
        fillProfileModel(model, appId, next, service.appValues(account.getId(), appId), Map.of());
        return "complete-profile";
    }

    @PostMapping("/complete-profile")
    String complete(@RequestParam("app") String appId,
                    @RequestParam(name = "continue", required = false) String next,
                    @RequestParam Map<String, String> form, Principal principal, Model model) {
        Account account = service.byUsername(principal.getName());
        try {
            service.saveAppValues(account.getId(), appId, appFields(form));
        } catch (AccountService.ValidationException e) {
            fillProfileModel(model, appId, next, appFields(form), e.getErrors());
            return "complete-profile";
        }
        return "redirect:" + safeContinue(next);
    }

    @GetMapping("/")
    String account(Principal principal, Model model) {
        Account account = service.byUsername(principal.getName());
        Map<String, Map<String, String>> perApp = new LinkedHashMap<>();
        for (String appId : apps.getApps().keySet()) {
            perApp.put(appId, service.appValues(account.getId(), appId));
        }
        model.addAttribute("account", account);
        model.addAttribute("apps", apps.getApps());
        model.addAttribute("perApp", perApp);
        return "account";
    }

    private void fillSignupModel(Model model, String appId, Map<String, String> values, Map<String, String> errors) {
        AppsProperties.App app = apps.app(appId);
        model.addAttribute("appId", app == null ? null : appId);
        model.addAttribute("app", app);
        model.addAttribute("fields", app == null ? List.of() : app.getFields());
        model.addAttribute("values", values);
        model.addAttribute("errors", errors);
    }

    private void fillProfileModel(Model model, String appId, String next,
                                  Map<String, String> values, Map<String, String> errors) {
        AppsProperties.App app = apps.app(appId);
        if (app == null) {
            throw new IllegalArgumentException("Unknown app");
        }
        model.addAttribute("appId", appId);
        model.addAttribute("app", app);
        model.addAttribute("fields", app.getFields());
        model.addAttribute("values", values);
        model.addAttribute("errors", errors);
        model.addAttribute("next", safeContinue(next));
    }

    /** Form fields named "f.phone" etc. belong to the app; the prefix keeps them apart from the rest. */
    private static Map<String, String> appFields(Map<String, String> form) {
        Map<String, String> out = new LinkedHashMap<>();
        form.forEach((k, v) -> {
            if (k.startsWith("f.")) {
                out.put(k.substring(2), v);
            }
        });
        return out;
    }

    /** Only ever go back to our own authorize endpoint or home, never to an outside URL. */
    private static String safeContinue(String next) {
        return next != null && next.startsWith("/oauth2/authorize?") ? next : "/";
    }

    private String appFromSavedRequest(HttpServletRequest request, HttpServletResponse response) {
        SavedRequest saved = requestCache.getRequest(request, response);
        if (saved == null) {
            return null;
        }
        String[] ids = saved.getParameterValues("client_id");
        return ids == null || ids.length == 0 ? null : ids[0];
    }

    private void signIn(String username, HttpServletRequest request, HttpServletResponse response) {
        UserDetails user = users.loadUserByUsername(username);
        // Same authorities a password sign-in gets, including the "signed in with a password at
        // this time" factor that ID tokens use for auth_time.
        List<GrantedAuthority> authorities = new ArrayList<>(user.getAuthorities());
        authorities.add(FactorGrantedAuthority.fromAuthority(FactorGrantedAuthority.PASSWORD_AUTHORITY));
        var auth = UsernamePasswordAuthenticationToken.authenticated(user, null, authorities);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        // A fresh session id after sign-up stops session fixation.
        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        contextRepository.saveContext(context, request, response);
    }
}
