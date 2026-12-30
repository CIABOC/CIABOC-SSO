#!/usr/bin/env bash
# Saves the database of the CIABOC Single Sign-On into backups/ and keeps the newest 30 files.
#
#   sudo bash deploy/backup.sh
#
# Every night at 01:30 (sudo crontab -e), with the path of this folder:
#   30 1 * * * bash /opt/ciaboc-sso/deploy/backup.sh
#
# Keep copies on another computer, together with .env: a backup can only be used with the SSO_SECRET_KEY from there.
# How to restore one is described in README.md.
set -euo pipefail
cd "$(dirname "$0")/.."
umask 077
mkdir -p backups

file="backups/ciaboc-sso-$(date +%Y-%m-%d-%H%M%S).dump"
docker compose exec -T db pg_dump -U ciaboc_sso -d ciaboc_sso -Fc > "$file.part"
mv "$file.part" "$file"
echo "Saved $(pwd)/$file ($(du -h "$file" | cut -f1))"

ls -1t backups/ciaboc-sso-*.dump | tail -n +31 | xargs -r rm --
