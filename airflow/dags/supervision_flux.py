"""Vérifie toutes les dix minutes que le flux temps réel est vivant."""
from datetime import datetime, timedelta

from airflow.decorators import dag, task
from airflow.exceptions import AirflowException
from airflow.providers.postgres.hooks.postgres import PostgresHook

from commun import ARGUMENTS, CONNEXION

RETARD_MAX = timedelta(minutes=5)


@dag(
    schedule="*/10 * * * *",
    start_date=datetime(2025, 1, 1),
    catchup=False,
    max_active_runs=1,
    default_args={**ARGUMENTS, "retries": 1, "retry_delay": timedelta(minutes=1)},
    tags=["supervision"],
    doc_md=__doc__,
)
def supervision_flux():
    @task
    def verifier_fraicheur():
        """Échoue si plus aucune mesure n'arrive."""
        retard = PostgresHook(CONNEXION).get_first("SELECT now() - max(horodatage) FROM etat_machines")[0]
        if retard is None:
            raise AirflowException("Aucune mesure reçue depuis l'installation")
        if retard > RETARD_MAX:
            raise AirflowException(f"Dernière mesure reçue il y a {retard}")

    @task
    def verifier_machines_muettes():
        """Échoue si une partie du parc a cessé d'émettre alors que le reste fonctionne."""
        muettes = PostgresHook(CONNEXION).get_records(
            """
            SELECT machine_id, horodatage
            FROM etat_machines
            WHERE horodatage < (SELECT max(horodatage) FROM etat_machines) - %s
            ORDER BY machine_id
            """,
            parameters=(RETARD_MAX,),
        )
        if muettes:
            liste = ", ".join(f"{machine} (depuis {date:%d/%m %H:%M})" for machine, date in muettes)
            raise AirflowException(f"Machines muettes : {liste}")

    verifier_fraicheur() >> verifier_machines_muettes()


supervision_flux()
