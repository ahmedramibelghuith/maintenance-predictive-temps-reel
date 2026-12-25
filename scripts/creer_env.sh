#!/usr/bin/env bash
# Crée .env à partir de .env.example en remplaçant chaque A_GENERER par un secret différent.
# Usage : creer_env.sh [local|aws]
#   local : S3 fourni par le conteneur RustFS (par défaut)
#   aws   : vrai S3 ; reprend S3_BUCKET, AWS_REGION et les clés AWS si elles sont déjà dans l'environnement
set -euo pipefail
cd "$(dirname "$0")/.."

mode=${1:-local}
if [[ $mode != local && $mode != aws ]]; then
  echo "Mode S3 inconnu : $mode (local ou aws)" >&2
  exit 1
fi

if [[ -e .env ]]; then
  echo ".env existe déjà, rien à faire"
  exit 0
fi

umask 077
while IFS= read -r ligne; do
  if [[ $mode == aws ]]; then
    case "$ligne" in
      COMPOSE_PROFILES=*|S3_ENDPOINT=*) ligne="${ligne%%=*}=" ;;
      S3_BUCKET=*) ligne="S3_BUCKET=${S3_BUCKET:-}" ;;
      AWS_REGION=*) ligne="AWS_REGION=${AWS_REGION:-${ligne#*=}}" ;;
      AWS_ACCESS_KEY_ID=*) ligne="AWS_ACCESS_KEY_ID=${AWS_ACCESS_KEY_ID:-}" ;;
      AWS_SECRET_ACCESS_KEY=*) ligne="AWS_SECRET_ACCESS_KEY=${AWS_SECRET_ACCESS_KEY:-}" ;;
    esac
  fi
  case "$ligne" in
    '#'*) ;;
    *=A_GENERER_FERNET) ligne="${ligne%%=*}=$(openssl rand -base64 32 | tr '+/' '-_')" ;;
    *=A_GENERER) ligne="${ligne%%=*}=$(openssl rand -hex 16)" ;;
  esac
  printf '%s\n' "$ligne"
done < .env.example > .env

echo ".env créé (S3 : $mode)"
if [[ $mode == aws ]] && grep -qE '^(S3_BUCKET|AWS_ACCESS_KEY_ID|AWS_SECRET_ACCESS_KEY)=$' .env; then
  echo "Reste à renseigner dans .env : $(grep -oE '^(S3_BUCKET|AWS_ACCESS_KEY_ID|AWS_SECRET_ACCESS_KEY)=$' .env | tr -d '=' | paste -sd' ')"
fi
