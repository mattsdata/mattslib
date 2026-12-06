package com.mattslib.accountsdemo;

import java.util.Map;
import java.util.TreeMap;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * A stand-in for any of Matts's apps. It signs in through option A (Keycloak) or option B
 * (custom Spring Boot), as "AI University" or as "Demo App", and shows what the token says.
 *
 * <p>The whole integration is the oauth2-client starter plus the registrations in
 * application.yml: this is what any Spring Boot app would add.
 */
@SpringBootApplication
public class DemoClientApplication {

    public static void main(String[] args) {
        SpringApplication.run(DemoClientApplication.class, args);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a.requestMatchers("/", "/error").permitAll().anyRequest().authenticated());
        http.oauth2Login(o -> o.loginPage("/").defaultSuccessUrl("/me", true));
        http.logout(l -> l.logoutSuccessUrl("/"));
        http.oauth2Client(Customizer.withDefaults());
        return http.build();
    }

    @Controller
    static class Pages {

        @GetMapping("/")
        String home() {
            return "home";
        }

        @GetMapping("/me")
        String me(@AuthenticationPrincipal OidcUser user, OAuth2AuthenticationToken auth, Model model) {
            String reg = auth.getAuthorizedClientRegistrationId();
            model.addAttribute("option", reg.startsWith("a-") ? "A · Keycloak" : "B · Custom Spring Boot");
            model.addAttribute("app", reg.endsWith("university") ? "AI University" : "Demo App");
            model.addAttribute("username", user.getPreferredUsername());
            model.addAttribute("email", user.getEmail());
            model.addAttribute("subject", user.getSubject());
            Object profile = user.getClaims().get("app_profile");
            model.addAttribute("appProfile", profile instanceof Map<?, ?> m ? new TreeMap<>(m) : Map.of());
            return "me";
        }
    }
}
