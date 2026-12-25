# Real-Time Predictive Maintenance

**English** | [Français](README.fr.md)

![Grafana dashboard: fleet status, health per machine, anomalies and detection quality](docs/tableau-de-bord.png)

## About

A streaming data pipeline that ingests industrial sensor readings, detects anomalies as they happen and shows the health of every machine on a live dashboard.

It replays two public datasets, NASA turbofan engines run to failure and labelled milling machine records, as if they came from a fleet of 15 machines. Each turbine learns its own normal behaviour, so failures are flagged ahead of time without training on past breakdowns.

The code, configuration and dashboard are in French. The identifiers you will meet are translated below.

## Tools

| Tool | Role |
|---|---|
| Apache Kafka 3.8 | Carries readings, anomalies and rejected messages |
| Apache Spark 3.5 (Scala) | Stateful stream processing and the daily batch job |
| Java 17 | Machine fleet simulator and Kafka producer |
| Apache Airflow 2.10 (Python) | Monitoring, quality metrics, daily archiving and purge |
| PostgreSQL 16 | Machine states, anomalies, aggregates |
| S3 (RustFS locally, or AWS) | Raw and compacted history in Parquet |
| Grafana 11 | Dashboard and alerting |
| Docker Compose | Runs the whole platform on one machine |
| Maven, JUnit, ScalaTest, GitHub Actions | Build, tests and CI |

## Architecture

![Architecture: the producer sends readings to Kafka, Spark processes them and writes to PostgreSQL and S3, Airflow runs the daily job, Grafana displays the results](docs/architecture.en.svg)

| Folder | Content |
|---|---|
| [producteur/](producteur/) | Fleet simulator in Java: replays the datasets into Kafka |
| [traitement/](traitement/) | Streaming job and daily batch in Scala |
| [airflow/](airflow/) | Monitoring, metrics and archiving DAGs |
| [postgres/](postgres/) | Roles and schema |
| [grafana/](grafana/) | Provisioned data source, dashboard and alert |
| [docker/](docker/) | Multi-stage Dockerfile shared by the three images |

## Getting started

You need Docker with about 8 GB of memory, `make` (`sudo apt install make`), `curl`, `openssl` and `python3`.

```bash
make demarrer   # creates .env, downloads the data, builds and starts everything
make etat       # shows container status
```

| Service | Address | Credentials (in `.env`) |
|---|---|---|
| Grafana | http://localhost:3000 | `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` |
| Airflow | http://localhost:8091 | `AIRFLOW_ADMIN_USER` / `AIRFLOW_ADMIN_PASSWORD` |
| Spark | http://localhost:8090 | |
| S3 console (local mode) | http://localhost:9001 | `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` |
| Kafka UI | http://localhost:8092 | `docker compose --profile outils up -d kafka-ui` |

Run `make` on its own to list the other commands. `make arreter` stops everything and keeps the data, `make nettoyer` deletes it.

## Data

| Source | Use |
|---|---|
| [NASA C-MAPSS](https://data.nasa.gov/dataset/cmapss-jet-engine-simulated-data), subsets FD001 and FD003 | 200 engines run to failure. Each simulated turbine goes through several of these lives. |
| [AI4I 2020](https://archive.ics.uci.edu/dataset/601/ai4i+2020+predictive+maintenance+dataset) (UCI, CC BY 4.0) | 10,000 milling machine records with labelled failures |

FD002 and FD004 are left out: they mix six flight regimes, so readings would have to be normalised per regime before being compared to a baseline.

The producer also distorts 1% of turbine readings (`TAUX_PICS`) by 0.5 to 3% to simulate sensor faults.

## Detection

**Turbines: statistical approach.** Each engine learns its baseline (mean and standard deviation per sensor) over its first 30 cycles. After that:

- `PIC` (spike): the value is more than 8 standard deviations away from the exponential moving average;
- `DERIVE` (drift): the moving average of at least 3 sensors is more than 3 standard deviations away from the baseline.

The health score, from 0 to 100, drops as sensor trends move away from the baseline.

**Milling machines: physical rules.** These use the limits published with AI4I: `DISSIPATION_THERMIQUE` (heat dissipation), `PUISSANCE` (power) and `SURCHARGE` (overstrain), plus `USURE_OUTIL` (tool wear) from 200 minutes.

Spark keeps the state of each machine with `flatMapGroupsWithState`. The detector itself does not depend on Spark, so it can be tested on its own.

### Results

Measured by the `indicateurs_detection` DAG over 1 h 10 min of execution (about 65,000 readings), with default settings:

| Metric | Value | Cases |
|---|---|---|
| Turbines: failures preceded by a drift alert | 100% | 184 |
| Turbines: median warning time | 48.5 cycles | 184 |
| Spikes: recall | 68% | 373 |
| Spikes: precision | 49% | 517 |
| Milling machines: recall | 85% | 735 |
| Milling machines: precision | 100% | 623 |

Some injected spikes are no larger than measurement noise, so they cannot be detected. Missed milling failures are mostly tool wear: in AI4I, 52 of the 339 failures match none of the three rules, and 43 of those come from tool wear.

A reading reaches PostgreSQL in roughly 10 to 25 seconds on a 12-core workstation.

## Design choices

- **Recovery without duplicates.** Spark may replay a micro-batch after a crash. Every PostgreSQL write uses `INSERT ... ON CONFLICT` on a natural key (machine, life, cycle). The `capteurs.anomalies` topic is delivered at least once.
- **Ordering per machine.** The machine ID is the Kafka key.
- **Invalid messages.** They go to `capteurs.rejets` with the reason for rejection.
- **Safe purge.** Airflow deletes detailed data older than 30 days only once its S3 archive has been checked.
- **Separate ground truth.** Real failures and injected spikes are used for evaluation only. The detector never reads them.

## DAGs

| DAG | Schedule | Role |
|---|---|---|
| `supervision_flux` | Every 10 min | Fails if the stream stops or a machine goes silent |
| `indicateurs_detection` | Hourly | Compares alerts with real failures |
| `historique_quotidien` | Daily at 01:30 UTC | Compacts the previous day on S3, computes the daily summary, checks it, purges |

## Configuration

All settings and secrets are environment variables, listed in [.env.example](.env.example). `make env` generates a `.env` file that Git ignores.

### S3 storage: local or AWS

| Mode | Command | Storage |
|---|---|---|
| Local (default) | `make env` | RustFS container, bucket created automatically |
| AWS | `make env S3=aws` | Existing AWS bucket, no S3 container started |

For AWS, values already set in your environment are reused. Fill in the others in `.env`:

```bash
export S3_BUCKET=my-bucket AWS_REGION=eu-west-3 AWS_ACCESS_KEY_ID=... AWS_SECRET_ACCESS_KEY=...
make env S3=aws
make demarrer
```

The IAM user must be able to list the bucket (`s3:ListBucket`) and read, write and delete its objects (`s3:GetObject`, `s3:PutObject`, `s3:DeleteObject`).

Choose the mode at install time. Spark checkpoints are tied to the bucket, so switching means starting over: run `make nettoyer`, then delete `.env`.

## Tests

```bash
make test        # Java and Scala tests
make test-dags   # checks that the DAGs load
```

## License

The code is under the [MIT](LICENSE) license. The datasets are not included and keep their own terms of use.
