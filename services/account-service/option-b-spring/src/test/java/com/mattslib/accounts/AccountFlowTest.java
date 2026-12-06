package com.mattslib.accounts;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Walks the real flow an app uses: sign up, authorize with PKCE, swap the code for tokens. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:accounts-test;DB_CLOSE_DELAY=-1",
        "accounts.data-dir=target/test-data"
})
@AutoConfigureMockMvc
class AccountFlowTest {

    private static final String UNI_REDIRECT = "http://localhost:8095/login/oauth2/code/b-university";
    private static final String DEMO_REDIRECT = "http://localhost:8095/login/oauth2/code/b-demo";
    private static final String VERIFIER = "a-long-random-code-verifier-for-pkce-tests-0123456789";

    @Autowired
    MockMvc mvc;

    @Test
    void discoveryNamesTheIssuer() throws Exception {
        mvc.perform(get("/.well-known/openid-configuration"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"issuer\":\"http://localhost:8190\"")));
    }

    @Test
    void signupThenLoginGivesTokenWithThisAppsFieldsOnly() throws Exception {
        MockHttpSession session = signup("asha", "asha@example.com", "ai-university",
                "f.displayName", "Asha K", "f.learningGoal", "Researcher");

        MvcResult authorize = mvc.perform(authorize("ai-university", UNI_REDIRECT).session(session))
                .andExpect(status().is3xxRedirection()).andReturn();
        String location = authorize.getResponse().getRedirectedUrl();
        assertThat(location).startsWith(UNI_REDIRECT + "?code=");
        String code = param(location, "code");

        String body = mvc.perform(post("/oauth2/token")
                        .param("grant_type", "authorization_code")
                        .param("code", code)
                        .param("redirect_uri", UNI_REDIRECT)
                        .param("client_id", "ai-university")
                        .param("code_verifier", VERIFIER))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        String idToken = jsonString(body, "id_token");
        String claims = new String(Base64.getUrlDecoder().decode(idToken.split("\\.")[1]), StandardCharsets.UTF_8);
        assertThat(claims).contains("\"preferred_username\":\"asha\"")
                .contains("\"displayName\":\"Asha K\"")
                .contains("\"learningGoal\":\"Researcher\"")
                .doesNotContain("phone");
    }

    @Test
    void secondAppAsksForItsOwnRequiredFieldsBeforeIssuingACode() throws Exception {
        MockHttpSession session = signup("ravi", "ravi@example.com", "ai-university", "f.displayName", "Ravi");

        MvcResult first = mvc.perform(authorize("demo-app", DEMO_REDIRECT).session(session))
                .andExpect(status().is3xxRedirection()).andReturn();
        String location = first.getResponse().getRedirectedUrl();
        assertThat(location).startsWith("/complete-profile?app=demo-app&continue=");

        String next = java.net.URLDecoder.decode(param(location, "continue"), StandardCharsets.UTF_8);
        mvc.perform(post("/complete-profile").session(session).with(csrf())
                        .param("app", "demo-app").param("continue", next)
                        .param("f.phone", "12").param("f.organisation", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Enter a valid phone number.")));

        MvcResult saved = mvc.perform(post("/complete-profile").session(session).with(csrf())
                        .param("app", "demo-app").param("continue", next)
                        .param("f.phone", "+44 7700 900123").param("f.organisation", "Matts Lab"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertThat(saved.getResponse().getRedirectedUrl()).startsWith("/oauth2/authorize?");

        mvc.perform(get(java.net.URI.create(saved.getResponse().getRedirectedUrl())).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(r -> assertThat(r.getResponse().getRedirectedUrl()).startsWith(DEMO_REDIRECT + "?code="));
    }

    @Test
    void continueCannotPointOutside() throws Exception {
        MockHttpSession session = signup("mina", "mina@example.com", "ai-university", "f.displayName", "Mina");
        mvc.perform(post("/complete-profile").session(session).with(csrf())
                        .param("app", "demo-app").param("continue", "https://evil.example/")
                        .param("f.phone", "+44 7700 900124").param("f.organisation", "X"))
                .andExpect(status().is3xxRedirection())
                .andExpect(r -> assertThat(r.getResponse().getRedirectedUrl()).isEqualTo("/"));
    }

    @Test
    void weakPasswordAndDuplicateUsernameAreRefused() throws Exception {
        signup("dup", "dup@example.com", "ai-university", "f.displayName", "Dup");
        mvc.perform(post("/signup").param("app", "ai-university").with(csrf())
                        .param("username", "DUP").param("email", "other@example.com").param("password", "short")
                        .param("f.displayName", "x"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("That username is taken.")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Use at least 10 characters.")));
    }

    private MockHttpSession signup(String user, String email, String app, String... fields) throws Exception {
        var req = post("/signup").param("app", app).with(csrf())
                .param("username", user).param("email", email).param("password", "correct horse battery");
        for (int i = 0; i < fields.length; i += 2) {
            req.param(fields[i], fields[i + 1]);
        }
        MvcResult r = mvc.perform(req).andExpect(status().is3xxRedirection()).andReturn();
        return (MockHttpSession) r.getRequest().getSession(false);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder authorize(
            String clientId, String redirect) throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(VERIFIER.getBytes(StandardCharsets.US_ASCII));
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        // A real browser sends these in the query string, and the endpoint reads them from there.
        String enc = java.net.URLEncoder.encode(redirect, StandardCharsets.UTF_8);
        return get(java.net.URI.create("/oauth2/authorize?response_type=code&client_id=" + clientId
                + "&scope=openid%20profile&redirect_uri=" + enc + "&state=s1"
                + "&code_challenge=" + challenge + "&code_challenge_method=S256"));
    }

    private static String param(String url, String name) {
        Matcher m = Pattern.compile("[?&]" + name + "=([^&]+)").matcher(url);
        assertThat(m.find()).as("param " + name + " in " + url).isTrue();
        return m.group(1);
    }

    private static String jsonString(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
        assertThat(m.find()).isTrue();
        return m.group(1);
    }
}
