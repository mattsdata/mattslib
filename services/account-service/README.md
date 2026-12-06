# Account service

One sign-up and sign-in for all of Matts's apps, where **each app can ask for its own extra
profile fields** (AI University needs a display name; another app may need phone and
organisation). Apps never see passwords: they send the user to the account service and get
back a signed OpenID Connect token.

Two prototypes are here to compare. Both run locally and cost nothing.

| | [Option A: Keycloak](option-a-keycloak/) | [Option B: custom Spring Boot](option-b-spring/) |
|---|---|---|
| What it is | Ready-made identity server, configured | Our own small service |
| Port | 8180 | 8190 |
| Per-app fields | User Profile + one client scope per app | `accounts.apps` in application.yml |
| Built in | Reset, email verify, lockout, 2FA, Google sign-in, admin console | Sign-up, sign-in, per-app fields |
| Look | Keycloak theme (can be re-themed) | Our own pages |
| Memory | about 1 GB with Postgres | about 300 MB |
| Upkeep | Update the image; config is data | All code is ours to secure and maintain |

**Recommendation:** Option A for anything public, because password handling, lockout and
recovery are where home-made auth goes wrong. Option B is useful to learn from and is fine for
private tools.

## How an app connects (both options)

A Spring Boot app adds `spring-boot-starter-oauth2-client` and a registration; nothing else.
See [`demo-client/`](demo-client/) (port 8095), which signs in through either option as
"AI University" or as "Demo App" and shows what the token says.

```yaml
spring.security.oauth2.client:
  registration.accounts:
    provider: accounts
    client-id: ai-university
    client-authentication-method: none      # public client + PKCE
    authorization-grant-type: authorization_code
    redirect-uri: "{baseUrl}/login/oauth2/code/{registrationId}"
    scope: [openid, profile, email]
  provider.accounts:
    issuer-uri: http://localhost:8180/realms/matts   # option A
    # issuer-uri: http://localhost:8190               # option B
```

The user id is the token's `sub`. An app keeps its own data per `sub` (for AI University:
progress per user instead of one shared `./data` folder).

Every app on `localhost` needs its own session cookie name
(`server.servlet.session.cookie.name`), because browsers share cookies across ports.

## Try both

1. Start option A (`option-a-keycloak/`) and option B (`option-b-spring/`).
2. Start `demo-client/` and open <http://localhost:8095>.
3. Sign up through "AI University", then open "Demo App" with the same account: it asks only for
   the fields Demo App needs.
