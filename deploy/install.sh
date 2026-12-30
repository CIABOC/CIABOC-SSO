#!/usr/bin/env bash
# Installs or updates the CIABOC Single Sign-On on an Ubuntu server (24.04 or 22.04).
#
#   sudo bash deploy/install.sh
#
# The first run asks four questions, writes the settings file (.env) with random secrets, and starts everything with
# HTTPS. Running it again keeps the settings and the data, and installs the version in this folder.
#
# Without questions (for example from a script), give the answers beforehand:
#   sudo SERVER_ADDRESS=192.168.1.50 RECEPTION_ADDRESS=https://192.168.1.50:8443 bash deploy/install.sh --yes
set -euo pipefail
# Unchanged files then give an unchanged image, so running this again does not restart the SSO without need.
export BUILDX_NO_DEFAULT_ATTESTATIONS=1
cd "$(dirname "$0")/.."

ASK=yes
[ "${1:-}" = "--yes" ] && ASK=no

step() { printf '\n\033[1m== %s\033[0m\n' "$1"; }
fail() { printf '\n\033[31m%s\033[0m\n' "$1" >&2; exit 1; }

# ask VARIABLE "question" "default": keeps a value that was already given
ask() {
  local name=$1 question=$2 default=$3 answer=""
  if [ -z "${!name:-}" ]; then
    if [ "$ASK" = yes ]; then
      read -r -p "$question [$default]: " answer || true
    fi
    printf -v "$name" '%s' "${answer:-$default}"
  fi
}

# secret LENGTH: random letters and digits
secret() { head -c 400 /dev/urandom | base64 -w0 | tr -dc 'A-HJ-NP-Za-km-z2-9' | cut -c "1-$1"; }

# A password the SSO accepts: letters and digits, without the username in it
password() {
  local candidate
  while true; do
    candidate=$(secret 14)
    if [[ $candidate == *[0-9]* && $candidate == *[A-Za-z]* && ${candidate,,} != *"${1,,}"* ]]; then
      printf '%s' "$candidate"
      return
    fi
  done
}

setting() { sed -n "s/^$1=//p" .env | tail -n 1; }

[ "$(id -u)" = 0 ] || fail "Please run this with sudo: sudo bash deploy/install.sh"

# ---------------------------------------------------------------- Docker
if ! command -v docker >/dev/null; then
  step "Installing Docker"
  apt-get update -q
  DEBIAN_FRONTEND=noninteractive apt-get install -y -q docker.io docker-compose-v2 docker-buildx
  systemctl enable --now docker
fi
docker compose version >/dev/null 2>&1 || fail "Docker is installed, but not Docker Compose. Install the package docker-compose-v2 (Docker from Ubuntu) or docker-compose-plugin (Docker from docker.com)."
docker info >/dev/null 2>&1 || fail "Docker is installed but not running. Try: sudo systemctl start docker"

# ---------------------------------------------------------------- settings
FIRST_INSTALL=no
if [ ! -f .env ]; then
  FIRST_INSTALL=yes
  step "Settings"
  ask SERVER_ADDRESS "Address of this server, as people type it in the browser (IP address or name)" "$(hostname -I | awk '{print $1}')"
  [[ $SERVER_ADDRESS =~ ^[A-Za-z0-9.-]+$ ]] || fail "'$SERVER_ADDRESS' is not an IP address or a name. Leave out https:// and the port."
  ask RECEPTION_ADDRESS "Address of the reception application" "https://$SERVER_ADDRESS:8443"
  [[ $RECEPTION_ADDRESS =~ ^https?://[A-Za-z0-9.:-]+$ ]] || fail "'$RECEPTION_ADDRESS' must look like https://192.168.1.50:8443"
  ask ADMIN_USERNAME "Username of the first administrator" "admin"
  [[ $ADMIN_USERNAME =~ ^[A-Za-z0-9._-]{3,50}$ ]] || fail "A username has 3 to 50 letters, digits, dots, hyphens or underscores."
  ask ADMIN_FULL_NAME "Full name of the first administrator" "SSO Administrator"
  [[ $ADMIN_FULL_NAME != *[\$\'\"\`\\]* ]] || fail "Please leave quotes, backslashes and dollar signs out of the name."

  umask 077
  cat > .env.new <<SETTINGS
# Written by deploy/install.sh. Every setting is explained in .env.example.
# Keep a copy of this file in a safe place: without SSO_SECRET_KEY a backup of the database cannot be used.
SSO_URL=https://$SERVER_ADDRESS:9443
COMPOSE_PROFILES=https
SSO_FORWARD_HEADERS=native
SITE_HOSTS=$SERVER_ADDRESS
SSO_HTTPS_PORT=9443

DB_PASSWORD=$(secret 40)
SSO_SECRET_KEY=$(secret 64)

SSO_ADMIN_USERNAME=$ADMIN_USERNAME
SSO_ADMIN_PASSWORD=$(password "$ADMIN_USERNAME")
SSO_ADMIN_FULL_NAME=$ADMIN_FULL_NAME

RECEPTION_URL=$RECEPTION_ADDRESS
RECEPTION_BACKEND_URL=http://ciaboc-vms-backend:8090
RECEPTION_CLIENT_SECRET=$(secret 48)
SETTINGS
  mv .env.new .env
  echo "Written to $(pwd)/.env (readable by root only)."
fi

# ---------------------------------------------------------------- start
step "Building and starting (the first time takes a few minutes)"
docker compose up -d --build --wait --remove-orphans || {
  docker compose ps
  fail "Not everything started. The reason is usually near the end of: sudo docker compose logs --tail 50"
}

if command -v ufw >/dev/null && ufw status | grep -q "Status: active"; then
  ufw allow "$(setting SSO_HTTPS_PORT)/tcp" comment "CIABOC SSO" >/dev/null
fi

# ---------------------------------------------------------------- done
step "Ready: $(setting SSO_URL)"
if [ "$FIRST_INSTALL" = yes ]; then
  cat <<DONE

  First administrator   $(setting SSO_ADMIN_USERNAME)
  Password              $(setting SSO_ADMIN_PASSWORD)   (a new one is chosen at the first sign-in)

  The browser warns about the certificate until it is installed on each computer once. It can be downloaded from
  $(setting SSO_URL)/certificate.crt

  Put these two lines into the .env of the reception application, then start or update it:

    SSO_URL=$(setting SSO_URL)
    SSO_CLIENT_SECRET=$(setting RECEPTION_CLIENT_SECRET)
DONE
else
  echo "Updated. Settings, accounts and connected applications are unchanged."
fi
