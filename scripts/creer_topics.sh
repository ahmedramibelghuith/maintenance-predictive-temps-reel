#!/usr/bin/env bash
set -euo pipefail

creer() {
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:29092 \
    --create --if-not-exists --topic "$1" --partitions "$2" --replication-factor 1 \
    --config retention.ms="$3"
}

UN_JOUR=86400000
creer capteurs.mesures 6 $((7 * UN_JOUR))
creer capteurs.anomalies 3 $((30 * UN_JOUR))
creer capteurs.rejets 1 $((30 * UN_JOUR))
