package com.mattslib.accounts;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;

/**
 * Two filter chains: the first serves the OpenID Connect endpoints apps talk to (authorize,
 * token, keys, discovery); the second serves the pages people see (login, sign-up, profile).
 */
@Configuration
public class SecurityConfig {

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerChain(HttpSecurity http, ProfileCompletionFilter profileFilter)
            throws Exception {
        http.oauth2AuthorizationServer(server -> {
            http.securityMatcher(server.getEndpointsMatcher());
            server.oidc(Customizer.withDefaults());
        });
        http.authorizeHttpRequests(a -> a.anyRequest().authenticated());
        // A browser that is not signed in yet is sent to our login page.
        http.exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(
                new LoginUrlAuthenticationEntryPoint("/login"),
                new MediaTypeRequestMatcher(MediaType.TEXT_HTML)));
        // After sign-in, but before a code is issued, ask for any fields this app still needs.
        http.addFilterAfter(profileFilter, SecurityContextHolderFilter.class);
        return http.build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain pagesChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(a -> a
                .requestMatchers("/login", "/signup", "/css/**", "/error").permitAll()
                .anyRequest().authenticated());
        http.formLogin(f -> f.loginPage("/login").permitAll());
        http.logout(l -> l.logoutSuccessUrl("/login?logout"));
        return http.build();
    }

    /** The filter runs only inside the chain above, not once more for every request. */
    @Bean
    FilterRegistrationBean<ProfileCompletionFilter> profileFilterRegistration(ProfileCompletionFilter filter) {
        FilterRegistrationBean<ProfileCompletionFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    UserDetailsService userDetailsService(AccountRepository accounts) {
        return username -> accounts.findByUsernameIgnoreCase(username)
                .map(a -> User.withUsername(a.getUsername()).password(a.getPasswordHash())
                        .roles("USER").build())
                .orElseThrow(() -> new UsernameNotFoundException("No such user"));
    }

    /** Every app in application.yml becomes a public client that must use PKCE. */
    @Bean
    RegisteredClientRepository registeredClientRepository(AppsProperties props) {
        List<RegisteredClient> clients = new ArrayList<>();
        for (Map.Entry<String, AppsProperties.App> e : props.getApps().entrySet()) {
            AppsProperties.App app = e.getValue();
            clients.add(RegisteredClient.withId(e.getKey())
                    .clientId(e.getKey())
                    .clientName(app.getName())
                    .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUris(uris -> uris.addAll(app.getRedirectUris()))
                    .postLogoutRedirectUris(uris -> uris.addAll(app.getPostLogoutRedirectUris()))
                    .scope(OidcScopes.OPENID).scope(OidcScopes.PROFILE).scope(OidcScopes.EMAIL)
                    .clientSettings(ClientSettings.builder()
                            .requireProofKey(true)
                            .requireAuthorizationConsent(false)
                            .build())
                    .tokenSettings(TokenSettings.builder()
                            .accessTokenTimeToLive(Duration.ofMinutes(15))
                            .build())
                    .build());
        }
        return new InMemoryRegisteredClientRepository(clients);
    }

    @Bean
    JWKSource<SecurityContext> jwkSource(AppsProperties props) {
        RSAKey key = SigningKey.loadOrCreate(Path.of(props.getDataDir()));
        return new ImmutableJWKSet<>(new JWKSet(key));
    }

    @Bean
    AuthorizationServerSettings authorizationServerSettings(AppsProperties props) {
        return AuthorizationServerSettings.builder().issuer(props.getIssuer()).build();
    }

    /**
     * Puts the shared details and this app's own fields into the tokens, so an app learns
     * everything it needs from the token alone.
     */
    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer(AccountService service) {
        return context -> {
            boolean idToken = OidcParameterNames.ID_TOKEN.equals(context.getTokenType().getValue());
            boolean accessToken = OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType());
            if (!idToken && !accessToken) {
                return;
            }
            Account account = service.byUsername(context.getPrincipal().getName());
            String appId = context.getRegisteredClient().getClientId();
            context.getClaims()
                    .subject(account.getId().toString())
                    .claim("preferred_username", account.getUsername())
                    .claim("email", account.getEmail())
                    .claim("app_profile", service.appValues(account.getId(), appId));
        };
    }
}
