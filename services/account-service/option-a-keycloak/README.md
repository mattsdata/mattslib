# Option A: Keycloak

A ready-made, widely used open-source identity server (Apache 2.0), run on your own machine.
Version 26.8.0. Port **8180**.

## What is set up

Everything is in [`realm/matts-realm.json`](realm/matts-realm.json), imported on first start:

- **Realm `matts`** ("Matts Accounts"): self sign-up on, password reset on, brute-force
  protection on, passwords of 10+ characters, access tokens live 15 minutes.
- **Two apps (clients)**, both public clients that must use PKCE:
  - `ai-university`: asks for *Name to show on your progress* (required) and *What do you want
    to learn?* (optional).
  - `demo-app`: asks for *Phone* and *Organisation* (required) and *Country* (optional).
- **Per-app fields** use Keycloak's declarative *User Profile*. Each field belongs to one app's
  client scope (`ai-university-profile`, `demo-app-profile`), so:
  - it is only shown and required when that app asks the user to sign in;
  - an existing user who opens a new app for the first time is asked only for that app's
    missing fields;
  - mappers put the fields into the token as `app_profile.<field>`, only for that app.

## Run it

With Docker (uses Postgres, keeps data in a volume):

```bash
cp .env.example .env   # then edit the two passwords
docker compose up -d
```

Without Docker (Java 21+, dev database, for trying out):

```bash
KC_ADMIN_PASSWORD=pick-one ./run-without-docker.sh
```

Admin console: <http://localhost:8180/admin> (user `admin`).

## Add a new app

In the admin console (or in the realm file for a fresh start):

1. *Client scopes* → create `<app>-profile`, add a *User Attribute* mapper per field with token
   claim name `app_profile.<field>`.
2. *Realm settings → User profile* → add each field with *Enabled when scope* and *Required
   when scope* set to `<app>-profile`.
3. *Clients* → create the client (public, standard flow, PKCE S256), add its redirect URI and
   the `<app>-profile` scope as a default scope.

## Notes

- The realm file is only imported when the realm does not exist yet. Later changes made in the
  admin console live in the database; export them with `kc.sh export --realm matts` to keep the
  file in step.
- `start-dev` serves plain HTTP. Before going public: `start` mode, HTTPS, a real hostname, SMTP
  for email verification and password reset, and backups of the Postgres volume.
