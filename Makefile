.DEFAULT_GOAL := aide
S3 ?= local
.PHONY: aide env donnees images demarrer arreter etat journaux test test-dags psql historique nettoyer

aide: ## Affiche cette aide
	@grep -E '^[a-z-]+:.*##' $(MAKEFILE_LIST) | awk -F ':.*## ' '{printf "  %-12s %s\n", $$1, $$2}'

env: ## Crée .env avec des secrets aléatoires (S3=local ou S3=aws)
	@bash scripts/creer_env.sh $(S3)

donnees: ## Télécharge les jeux de données
	@bash scripts/telecharger_donnees.sh

images: ## Compile, teste et construit les images
	docker compose build

demarrer: env donnees ## Démarre toute la plateforme
	docker compose up -d --build

arreter: ## Arrête les conteneurs en gardant les données
	docker compose --profile outils down

etat: ## Affiche l'état des conteneurs
	docker compose ps

journaux: ## Suit les journaux du flux Spark
	docker compose logs -f flux

test: ## Lance les tests Java et Scala dans un conteneur Maven
	docker run --rm -v "$(CURDIR)":/src:ro -v maintenance-m2:/root/.m2 maven:3.9.9-eclipse-temurin-17 \
	  bash -c "mkdir /travail && cd /src && cp -r pom.xml producteur traitement /travail && cd /travail && mvn -B -ntp verify"

test-dags: ## Vérifie que les DAGs se chargent
	docker compose run --rm --no-deps -v "$(CURDIR)/airflow/tests":/tests:ro airflow-scheduler python /tests/test_dags.py

psql: ## Ouvre un terminal SQL
	docker compose exec postgres sh -c 'psql -U "$$POSTGRES_USER" "$$POSTGRES_DB"'

historique: ## Lance l'historisation d'une journée : make historique JOUR=2025-01-06
	docker compose exec airflow-scheduler airflow dags trigger historique_quotidien --conf '{"jour": "$(JOUR)"}'

nettoyer: ## Supprime les conteneurs ET toutes les données
	docker compose --profile outils --profile s3-local down -v
