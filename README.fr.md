# Maintenance prédictive temps réel

[English](README.md) | **Français**

![Tableau de bord Grafana : état du parc, santé par machine, anomalies et qualité de la détection](docs/tableau-de-bord.png)

## À propos

Pipeline de données en continu qui ingère les mesures de capteurs industriels, détecte les anomalies au fil de l'eau et affiche la santé de chaque machine sur un tableau de bord.

Il rejoue deux jeux de données publics, des turboréacteurs de la NASA suivis jusqu'à la panne et des relevés étiquetés de machines-outils, comme s'ils venaient d'un parc de 15 machines. Chaque turbine apprend son propre comportement normal : les pannes sont signalées à l'avance, sans entraînement sur des pannes passées.

## Outils

| Outil | Rôle |
|---|---|
| Apache Kafka 3.8 | Transporte les mesures, les anomalies et les messages rejetés |
| Apache Spark 3.5 (Scala) | Traitement du flux avec état et traitement quotidien |
| Java 17 | Simulateur de parc et producteur Kafka |
| Apache Airflow 2.10 (Python) | Supervision, indicateurs de qualité, archivage quotidien et purge |
| PostgreSQL 16 | États des machines, anomalies, agrégats |
| S3 (RustFS en local, ou AWS) | Historique brut et compacté en Parquet |
| Grafana 11 | Tableau de bord et alerte |
| Docker Compose | Fait tourner toute la plateforme sur un poste |
| Maven, JUnit, ScalaTest, GitHub Actions | Construction, tests et CI |

## Architecture

![Architecture : le producteur envoie les mesures dans Kafka, Spark les traite et alimente PostgreSQL et S3, Airflow orchestre le traitement quotidien, Grafana affiche les résultats](docs/architecture.svg)

| Dossier | Contenu |
|---|---|
| [producteur/](producteur/) | Simulateur de parc en Java : rejoue les jeux de données dans Kafka |
| [traitement/](traitement/) | Flux temps réel et traitement quotidien en Scala |
| [airflow/](airflow/) | DAGs de supervision, d'indicateurs et d'historisation |
| [postgres/](postgres/) | Rôles et schéma |
| [grafana/](grafana/) | Source de données, tableau de bord et alerte provisionnés |
| [docker/](docker/) | Dockerfile multi-étapes commun aux trois images |

## Démarrage

Prérequis : Docker avec environ 8 Go de mémoire, `make` (`sudo apt install make`), `curl`, `openssl` et `python3`.

```bash
make demarrer   # crée .env, télécharge les données, construit et lance tout
make etat
```

| Service | Adresse | Identifiants (dans `.env`) |
|---|---|---|
| Grafana | http://localhost:3000 | `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` |
| Airflow | http://localhost:8091 | `AIRFLOW_ADMIN_USER` / `AIRFLOW_ADMIN_PASSWORD` |
| Spark | http://localhost:8090 | |
| Console S3 (mode local) | http://localhost:9001 | `AWS_ACCESS_KEY_ID` / `AWS_SECRET_ACCESS_KEY` |
| Kafka UI | http://localhost:8092 | `docker compose --profile outils up -d kafka-ui` |

`make` sans argument liste les autres commandes. `make arreter` conserve les données, `make nettoyer` les supprime.

## Données

| Source | Utilisation |
|---|---|
| [NASA C-MAPSS](https://data.nasa.gov/dataset/cmapss-jet-engine-simulated-data), sous-ensembles FD001 et FD003 | 200 moteurs suivis jusqu'à la panne. Chaque turbine simulée enchaîne plusieurs de ces vies. |
| [AI4I 2020](https://archive.ics.uci.edu/dataset/601/ai4i+2020+predictive+maintenance+dataset) (UCI, CC BY 4.0) | 10 000 relevés de machines-outils avec pannes étiquetées |

FD002 et FD004 sont écartés : ils mélangent six régimes de vol, et il faudrait normaliser par régime avant de comparer une mesure à sa référence.

Le producteur fausse aussi 1 % des relevés de turbine (`TAUX_PICS`) de 0,5 à 3 %, pour simuler des défauts de capteur.

## Détection

**Turbines : approche statistique.** Chaque moteur apprend sa référence (moyenne et écart-type par capteur) sur ses 30 premiers cycles. Ensuite :

- `PIC` : la valeur s'écarte de plus de 8 écarts-types de la moyenne mobile exponentielle ;
- `DERIVE` : la moyenne mobile d'au moins 3 capteurs s'écarte de plus de 3 écarts-types de la référence.

Le score de santé, de 0 à 100, décroît avec l'écart moyen des tendances à la référence.

**Machines-outils : règles physiques.** Les limites publiées avec AI4I : `DISSIPATION_THERMIQUE`, `PUISSANCE`, `SURCHARGE`, plus `USURE_OUTIL` à partir de 200 minutes.

L'état de chaque machine est conservé par `flatMapGroupsWithState`. Le détecteur lui-même ne dépend pas de Spark, ce qui permet de le tester seul.

### Résultats

Mesurés par le DAG `indicateurs_detection` sur 1 h 10 d'exécution (environ 65 000 mesures), avec les réglages par défaut :

| Indicateur | Valeur | Cas observés |
|---|---|---|
| Turbines : pannes précédées d'une alerte de dérive | 100 % | 184 |
| Turbines : avance médiane de l'alerte | 48,5 cycles | 184 |
| Pics : rappel | 68 % | 373 |
| Pics : précision | 49 % | 517 |
| Machines-outils : rappel | 85 % | 735 |
| Machines-outils : précision | 100 % | 623 |

Une partie des pics injectés est de l'ordre du bruit de mesure, donc indétectable. Les pannes d'usinage manquées sont surtout des ruptures par usure : dans AI4I, 52 pannes sur 339 ne relèvent d'aucune des trois règles, dont 43 dues à l'usure de l'outil.

Une mesure apparaît dans PostgreSQL au bout de 10 à 25 secondes environ sur un poste à 12 cœurs.

## Choix techniques

- **Reprise sans doublon.** Spark peut rejouer un micro-lot après un arrêt. Toutes les écritures PostgreSQL passent par `INSERT ... ON CONFLICT` sur une clé naturelle (machine, vie, cycle). Le topic `capteurs.anomalies` est livré au moins une fois.
- **Ordre par machine.** L'identifiant de la machine sert de clé Kafka.
- **Messages invalides.** Ils partent dans `capteurs.rejets` avec le motif du rejet.
- **Purge prudente.** Airflow supprime les données détaillées de plus de 30 jours seulement si leur archivage sur S3 a été contrôlé.
- **Vérité terrain séparée.** Les pannes réelles et les pics injectés servent à l'évaluation. Le détecteur ne les lit jamais.

## DAGs

| DAG | Fréquence | Rôle |
|---|---|---|
| `supervision_flux` | 10 min | Échoue si le flux s'arrête ou si une machine devient muette |
| `indicateurs_detection` | 1 h | Compare les alertes aux pannes réelles |
| `historique_quotidien` | Chaque jour à 1 h 30 UTC | Compacte la veille sur S3, calcule le résumé journalier, contrôle, purge |

## Configuration

Tous les réglages et secrets sont des variables d'environnement, décrites dans [.env.example](.env.example). `make env` génère un `.env` ignoré par Git.

### Stockage S3 : local ou AWS

| Mode | Commande | Stockage |
|---|---|---|
| Local (par défaut) | `make env` | Conteneur RustFS, bucket créé automatiquement |
| AWS | `make env S3=aws` | Bucket AWS existant, aucun conteneur S3 démarré |

Pour AWS, les valeurs déjà présentes dans l'environnement sont reprises, les autres sont à compléter dans `.env` :

```bash
export S3_BUCKET=mon-bucket AWS_REGION=eu-west-3 AWS_ACCESS_KEY_ID=... AWS_SECRET_ACCESS_KEY=...
make env S3=aws
make demarrer
```

L'utilisateur IAM doit pouvoir lister le bucket (`s3:ListBucket`) et lire, écrire et supprimer ses objets (`s3:GetObject`, `s3:PutObject`, `s3:DeleteObject`).

Le mode se choisit à l'installation. Les checkpoints Spark sont liés au bucket : pour en changer, repartir de zéro avec `make nettoyer`, puis supprimer `.env`.

## Tests

```bash
make test        # tests Java et Scala
make test-dags   # chargement des DAGs
```

## Licence

Code sous licence [MIT](LICENSE). Les jeux de données ne sont pas inclus et gardent leurs propres conditions d'utilisation.
