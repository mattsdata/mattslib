# Option B: custom Spring Boot account service

A small OpenID Connect provider built only from Spring parts (Spring Boot 4.2, Spring Security
7.2 with its built-in authorization server). Port **8190**.

## What it does

- Sign up, sign in, sign out; passwords hashed with BCrypt (10+ characters).
- Every app is listed in [`application.yml`](src/main/resources/application.yml) under
  `accounts.apps`, with its redirect URIs and the **extra fields** it needs
  (`text`, `email`, `tel` or `select`, required or optional). Adding an app is a config change.
- On sign-up through an app, the form shows that app's fields.
- When a signed-in user opens another app whose required fields they have not filled,
  `ProfileCompletionFilter` shows a "needs a few more details" page first, then carries on.
- Tokens carry `preferred_username`, `email` and `app_profile` with **only that app's** fields.
- Apps are public clients and must use PKCE; access tokens live 15 minutes.
- The signing key and an H2 file database live in `./data` (git-ignored).

## Run it

```bash
mvn spring-boot:run
```

Discovery: <http://localhost:8190/.well-known/openid-configuration>.
My account page: <http://localhost:8190/>.

## Tests

`mvn test` runs the real flow: sign up, authorize with PKCE, swap the code for tokens, check
that each app's token holds only its own fields, that a second app asks for its missing fields
first, that `continue` cannot send the browser to another site, and that weak passwords and
duplicate usernames are refused.

## What it does not have yet (Keycloak has these built in)

Email verification and password reset (needs SMTP), sign-in lockout after many failures,
two-factor sign-in, Google sign-in, an admin screen, refresh tokens, and a Postgres profile.
Each is real work and security-sensitive.
