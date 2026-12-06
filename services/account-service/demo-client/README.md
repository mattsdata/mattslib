# Demo client

A stand-in for any app, on port **8095**. It signs in through option A (Keycloak, 8180) or
option B (custom, 8190), as "AI University" or "Demo App", and shows the user id, email and the
app's own profile fields from the token.

```bash
mvn spring-boot:run
```

The integration is only `spring-boot-starter-oauth2-client` plus the registrations in
`application.yml`.
