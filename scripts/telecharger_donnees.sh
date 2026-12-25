#!/usr/bin/env bash
# Télécharge les jeux de données publics dans donnees/ et vérifie leur empreinte.
set -euo pipefail
cd "$(dirname "$0")/../donnees"

URL_CMAPSS="https://data.nasa.gov/docs/legacy/CMAPSSData.zip"
SHA_CMAPSS="74bef434a34db25c7bf72e668ea4cd52afe5f2cf8e44367c55a82bfd91a5a34f"
URL_AI4I="https://archive.ics.uci.edu/static/public/601/ai4i+2020+predictive+maintenance+dataset.zip"
SHA_AI4I="f601f14294bcf190f9d720676b7f0aea46a26cde9ab8ebc7b4f8174d9d26b252"

recuperer() {
  local url=$1 empreinte=$2 archive
  shift 2
  if ls "$@" >/dev/null 2>&1; then
    echo "Déjà présent : $*"
    return
  fi
  archive=$(mktemp)
  curl -fL --connect-timeout 15 --retry 8 --retry-connrefused -sS -o "$archive" "$url"
  echo "$empreinte  $archive" | sha256sum --check --quiet
  python3 - "$archive" "$@" <<'PY'
import sys
import zipfile

with zipfile.ZipFile(sys.argv[1]) as archive:
    for nom in sys.argv[2:]:
        archive.extract(nom)
PY
  rm -f "$archive"
  echo "Téléchargé : $*"
}

recuperer "$URL_CMAPSS" "$SHA_CMAPSS" train_FD001.txt train_FD003.txt &
cmapss=$!
recuperer "$URL_AI4I" "$SHA_AI4I" ai4i2020.csv &
ai4i=$!
wait "$cmapss"
wait "$ai4i"
