#!/bin/sh
set -eu

psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" \
  -v mdp_airflow="$AIRFLOW_DB_PASSWORD" -v mdp_grafana="$GRAFANA_DB_PASSWORD" <<'SQL'
CREATE ROLE airflow LOGIN PASSWORD :'mdp_airflow';
CREATE DATABASE airflow OWNER airflow;

CREATE ROLE grafana LOGIN PASSWORD :'mdp_grafana';
ALTER ROLE grafana SET default_transaction_read_only = on;
GRANT USAGE ON SCHEMA public TO grafana;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO grafana;
SQL
