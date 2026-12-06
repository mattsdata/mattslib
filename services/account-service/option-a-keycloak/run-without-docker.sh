#!/usr/bin/env bash
# Runs option A without Docker: downloads Keycloak once and starts it with Java 21+.
# Uses Keycloak's built-in dev database, so it is for trying things out only.
set -euo pipefail
cd "$(dirname "$0")"
VERSION=26.8.0
if [ ! -d "keycloak-$VERSION" ]; then
  curl -fsSL -o keycloak.zip "https://github.com/keycloak/keycloak/releases/download/$VERSION/keycloak-$VERSION.zip"
  unzip -q keycloak.zip && rm keycloak.zip
fi
mkdir -p "keycloak-$VERSION/data/import"
cp realm/matts-realm.json "keycloak-$VERSION/data/import/"
: "${KC_ADMIN_PASSWORD:?set KC_ADMIN_PASSWORD first, e.g. KC_ADMIN_PASSWORD=... ./run-without-docker.sh}"
KC_BOOTSTRAP_ADMIN_USERNAME=admin KC_BOOTSTRAP_ADMIN_PASSWORD="$KC_ADMIN_PASSWORD" \
  exec "keycloak-$VERSION/bin/kc.sh" start-dev --http-port=8180 --import-realm
