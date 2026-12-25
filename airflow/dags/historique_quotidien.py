"""Historise la veille sur S3 et dans PostgreSQL, puis purge les données détaillées trop anciennes."""
import os
from datetime import datetime

from airflow.decorators import dag, task
from airflow.exceptions import AirflowException
from airflow.models.param import Param
from airflow.operators.bash import BashOperator
from airflow.providers.common.sql.operators.sql import SQLExecuteQueryOperator
from airflow.providers.postgres.hooks.postgres import PostgresHook

from commun import ARGUMENTS, CONNEXION

JOUR = "{{ params.jour or (data_interval_start | ds) }}"


@dag(
    schedule="30 1 * * *",
    start_date=datetime(2025, 1, 1),
    catchup=False,
    max_active_runs=1,
    default_args=ARGUMENTS,
    params={
        "jour": Param(None, type=["null", "string"], format="date", description="Journée à traiter, la veille par défaut")
    },
    tags=["historisation"],
    doc_md=__doc__,
)
def historique_quotidien():
    historiser = BashOperator(
        task_id="historiser",
        bash_command="""
        spark-submit \
          --master spark://spark-master:7077 \
          --class com.maintenance.lot.HistoriqueJournalier \
          --driver-memory 512m \
          --executor-memory 768m \
          --conf spark.cores.max=2 \
          --conf spark.sql.shuffle.partitions=8 \
          /opt/spark/app/traitement.jar --jour "$JOUR"
        """,
        env={"JOUR": JOUR},
        append_env=True,
    )

    @task
    def controler(jour: str):
        """Le détecteur écrit une ligne par mesure : S3 doit en contenir autant."""
        archivees, attendues = PostgresHook(CONNEXION).get_first(
            """
            SELECT j.nb_mesures,
                   (SELECT count(*)
                    FROM sante_historique s
                    WHERE s.horodatage >= j.jour::timestamp AT TIME ZONE 'UTC'
                      AND s.horodatage < (j.jour + 1)::timestamp AT TIME ZONE 'UTC'
                      -- l'archivage en continu a jusqu'à une minute de retard
                      AND s.horodatage < j.archive_le - interval '3 minutes')
            FROM journal_archivage j
            WHERE j.jour = %s
            """,
            parameters=(jour,),
        )
        if archivees < attendues:
            raise AirflowException(f"{archivees} mesures sur S3 pour {attendues} attendues le {jour}")

    purger = SQLExecuteQueryOperator(
        task_id="purger",
        conn_id=CONNEXION,
        sql="sql/purge.sql",
        parameters={"retention": int(os.environ.get("RETENTION_JOURS", "30"))},
    )

    historiser >> controler(JOUR) >> purger


historique_quotidien()
