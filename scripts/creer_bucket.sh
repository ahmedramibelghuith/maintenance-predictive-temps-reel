#!/usr/bin/env bash
set -euo pipefail

for _ in $(seq 30); do
  if aws s3api head-bucket --bucket "$S3_BUCKET" 2>/dev/null; then
    echo "Bucket $S3_BUCKET prêt"
    exit 0
  fi
  aws s3 mb "s3://$S3_BUCKET" || sleep 2
done
echo "Impossible de créer le bucket $S3_BUCKET" >&2
exit 1
