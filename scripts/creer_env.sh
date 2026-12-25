#!/usr/bin/env bash
# Crée .env à partir de .env.example en remplaçant chaque A_GENERER par un secret différent.
set -euo pipefail
cd "$(dirname "$0")/.."

if [[ -e .env ]]; then
  echo ".env existe déjà, rien à faire"
  exit 0
fi

umask 077
while IFS= read -r ligne; do
  case "$ligne" in
    '#'*) ;;
    *=A_GENERER_FERNET) ligne="${ligne%%=*}=$(openssl rand -base64 32 | tr '+/' '-_')" ;;
    *=A_GENERER) ligne="${ligne%%=*}=$(openssl rand -hex 16)" ;;
  esac
  printf '%s\n' "$ligne"
done < .env.example > .env
echo ".env créé"
